package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogRatingEnrichmentPort.RatingEnrichment;
import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.application.port.out.CatalogSyncStateRepository.SyncState;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.CollectionDetails;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class SyncMediaCatalogUseCase {
    public static final int DEFAULT_BACKFILL_BATCH_SIZE = 20;
    public static final int DEFAULT_OMDB_BATCH_SIZE = 20;
    public static final int MAX_TMDB_DISCOVERY_PAGE = 500;
    public static final List<String> DISCOVERY_FEEDS = List.of(
            "movie/popular",
            "movie/top_rated",
            "tv/popular",
            "tv/top_rated"
    );

    private final MediaItemRepository mediaItemRepository;
    private final MediaCatalogLookupPort catalogLookup;
    private final CatalogSyncStateRepository syncStateRepository;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
    private final Clock clock;
    private final int maxCatalogItems;
    private final int discoveryMinVotes;
    private final int tmdbBatchSize;
    private final Object syncLock = new Object();

    public SyncMediaCatalogUseCase(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogSyncStateRepository syncStateRepository,
            Clock clock,
            int maxCatalogItems,
            int discoveryMinVotes
    ) {
        this(
                mediaItemRepository,
                catalogLookup,
                syncStateRepository,
                null,
                clock,
                maxCatalogItems,
                discoveryMinVotes,
                DEFAULT_BACKFILL_BATCH_SIZE
        );
    }

    public SyncMediaCatalogUseCase(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogSyncStateRepository syncStateRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            Clock clock,
            int maxCatalogItems,
            int discoveryMinVotes
    ) {
        this(
                mediaItemRepository,
                catalogLookup,
                syncStateRepository,
                enrichmentRepository,
                clock,
                maxCatalogItems,
                discoveryMinVotes,
                DEFAULT_BACKFILL_BATCH_SIZE
        );
    }

    public SyncMediaCatalogUseCase(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogSyncStateRepository syncStateRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            Clock clock,
            int maxCatalogItems,
            int discoveryMinVotes,
            int tmdbBatchSize
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        this.catalogLookup = Objects.requireNonNull(catalogLookup, "catalogLookup must not be null");
        this.syncStateRepository = Objects.requireNonNull(syncStateRepository, "syncStateRepository must not be null");
        this.enrichmentRepository = enrichmentRepository;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.maxCatalogItems = Math.max(0, maxCatalogItems);
        this.discoveryMinVotes = Math.max(0, discoveryMinVotes);
        this.tmdbBatchSize = tmdbBatchSize > 0 ? tmdbBatchSize : DEFAULT_BACKFILL_BATCH_SIZE;
    }

    public SyncReport execute() {
        synchronized (syncLock) {
            int backfilledCount = runTmdbBackfill();
            int discoveredCount = runTmdbDiscovery();
            int omdbEnrichedCount = runOmdbEnrichment();
            return new SyncReport(backfilledCount, discoveredCount, omdbEnrichedCount);
        }
    }

    public TmdbSyncReport executeTmdbPass() {
        synchronized (syncLock) {
            int backfilledCount = runTmdbBackfill();
            int discoveredCount = runTmdbDiscovery();
            return new TmdbSyncReport(backfilledCount, discoveredCount);
        }
    }

    public int executeOmdbPass() {
        synchronized (syncLock) {
            return runOmdbEnrichment();
        }
    }

    private int runTmdbBackfill() {
        List<MediaItem> candidates = mediaItemRepository.findItemsNeedingTmdbEnrichment(tmdbBatchSize);
        if (candidates.isEmpty()) {
            return 0;
        }
        List<BackfillMatch> matches = new ArrayList<>();
        List<Long> candidateTmdbIds = new ArrayList<>();
        for (MediaItem existing : candidates) {
            LookupOutcome outcome;
            if (existing.tmdbId() != null) {
                outcome = catalogLookup.lookupByTmdbId(existing.tmdbId(), existing.mediaType());
            } else if (existing.imdbId() != null) {
                outcome = catalogLookup.lookupByImdbId(
                        existing.imdbId(),
                        existing.source() == MetadataSource.CSV ? existing.mediaType() : null
                );
            } else {
                continue;
            }
            if (outcome instanceof LookupOutcome.Found found) {
                matches.add(new BackfillMatch(existing, found.item(), found.enrichment()));
                if (found.item().tmdbId() != null) {
                    candidateTmdbIds.add(found.item().tmdbId());
                }
            } else if (outcome instanceof LookupOutcome.RateLimited) {
                break;
            }
        }
        if (matches.isEmpty()) {
            return 0;
        }

        Map<TmdbMediaKey, UUID> existingTmdbOwners = new HashMap<>();
        if (!candidateTmdbIds.isEmpty()) {
            for (MediaItem byTmdb : mediaItemRepository.findByTmdbIds(candidateTmdbIds)) {
                if (byTmdb.tmdbId() != null && byTmdb.mediaType() != null) {
                    existingTmdbOwners.put(new TmdbMediaKey(byTmdb.tmdbId(), byTmdb.mediaType()), byTmdb.id().value());
                }
            }
        }

        Set<TmdbMediaKey> claimedInBatch = new HashSet<>();
        List<MediaItem> updated = new ArrayList<>(matches.size());
        for (BackfillMatch match : matches) {
            Long tmdbId = match.fetched().tmdbId();
            MediaType fetchedType = match.fetched().mediaType();
            boolean tmdbCollision = false;
            if (tmdbId != null && fetchedType != null) {
                TmdbMediaKey tmdbKey = new TmdbMediaKey(tmdbId, fetchedType);
                UUID ownerId = existingTmdbOwners.get(tmdbKey);
                if ((ownerId != null && !ownerId.equals(match.existing().id().value()))
                        || !claimedInBatch.add(tmdbKey)) {
                    tmdbCollision = true;
                }
            }
            updated.add(mergeAuthoritative(match.existing(), match.fetched(), !tmdbCollision));
        }

        mediaItemRepository.upsertAuthoritative(updated);
        persistEnrichments(matches);
        return updated.size();
    }

    private void persistEnrichments(List<BackfillMatch> matches) {
        if (enrichmentRepository == null) {
            return;
        }
        Map<Long, CollectionDetails> batchCollections = new HashMap<>();
        Instant now = clock.instant();
        for (BackfillMatch match : matches) {
            CatalogEnrichment enrichment = match.enrichment();
            if (enrichment == null) {
                continue;
            }
            Long movieTmdbId = match.fetched().tmdbId() != null ? match.fetched().tmdbId() : match.existing().tmdbId();
            CatalogEnrichment resolved = resolveCollectionPosition(enrichment, match.existing(), movieTmdbId, batchCollections, now);
            enrichmentRepository.saveEnrichment(match.existing().id(), resolved);
        }
    }

    private CatalogEnrichment resolveCollectionPosition(
            CatalogEnrichment enrichment,
            MediaItem existing,
            Long movieTmdbId,
            Map<Long, CollectionDetails> batchCollections,
            Instant now
    ) {
        Franchise ref = enrichment.franchise();
        if (ref == null || movieTmdbId == null) {
            return enrichment;
        }
        Integer existingPart = existing != null
                && existing.franchise() != null
                && existing.franchise().franchiseTmdbId() == ref.tmdbCollectionId()
                ? existing.franchise().partNumber()
                : null;
        Integer currentPart = enrichment.franchisePlacement() != null
                && enrichment.franchisePlacement().partNumber() != null
                ? enrichment.franchisePlacement().partNumber()
                : existingPart;
        CollectionDetails details = batchCollections.get(ref.tmdbCollectionId());
        if (details == null) {
            Optional<Franchise> cached = enrichmentRepository.findFranchise(ref.tmdbCollectionId());
            boolean needsFetch = cached.isEmpty()
                    || cached.get().totalParts() == null
                    || cached.get().expiresAt().isBefore(now)
                    || currentPart == null;
            if (!needsFetch) {
                return enrichment.withFranchise(cached.get(), currentPart);
            }
            Optional<CollectionDetails> fetched = catalogLookup.fetchCollection(ref.tmdbCollectionId());
            if (fetched.isEmpty()) {
                return cached.map(franchise -> enrichment.withFranchise(franchise, currentPart)).orElse(enrichment);
            }
            details = fetched.get();
            batchCollections.put(ref.tmdbCollectionId(), details);
            enrichmentRepository.saveFranchise(new Franchise(
                    details.collectionId(),
                    details.name(),
                    details.posterPath(),
                    details.totalParts(),
                    now,
                    now.plus(180L, ChronoUnit.DAYS)
            ));
        }
        int index = details.orderedMovieIds().indexOf(movieTmdbId);
        Integer position = index >= 0 ? index + 1 : currentPart;
        return enrichment.withFranchise(
                new Franchise(
                        details.collectionId(),
                        details.name(),
                        details.posterPath(),
                        details.totalParts(),
                        now,
                        now.plus(180L, ChronoUnit.DAYS)
                ),
                position
        );
    }

    private int runTmdbDiscovery() {
        long currentCount = mediaItemRepository.countAll();
        if (currentCount >= maxCatalogItems) {
            return 0;
        }
        int totalInserted = 0;
        for (String feed : DISCOVERY_FEEDS) {
            if (currentCount + totalInserted >= maxCatalogItems) {
                break;
            }
            SyncState currentState = syncStateRepository.findByFeedName(feed)
                    .orElse(new SyncState(feed, 1, null));
            int page = Math.max(1, currentState.nextPage());
            List<MediaItem> pageItems = catalogLookup.discoverPage(feed, page, discoveryMinVotes);
            List<MediaItem> newItems = filterOutExisting(pageItems);
            if (!newItems.isEmpty()) {
                mediaItemRepository.insertMissing(newItems);
                totalInserted += newItems.size();
            }
            int nextPage = (pageItems.isEmpty() || page >= MAX_TMDB_DISCOVERY_PAGE) ? 1 : page + 1;
            syncStateRepository.save(new SyncState(feed, nextPage, clock.instant()));
        }
        return totalInserted;
    }

    private int runOmdbEnrichment() {
        List<MediaItem> candidates = mediaItemRepository.findItemsNeedingOmdbEnrichment(DEFAULT_OMDB_BATCH_SIZE);
        if (candidates.isEmpty()) {
            return 0;
        }
        List<MediaItem> enriched = new ArrayList<>();
        Map<MediaId, String> awardsByMediaId = new HashMap<>();
        for (MediaItem existing : candidates) {
            Optional<RatingEnrichment> updated = catalogLookup.enrichRatings(existing);
            if (updated.isPresent()) {
                RatingEnrichment ratingEnrichment = updated.get();
                enriched.add(ratingEnrichment.item());
                if (ratingEnrichment.awardsText() != null) {
                    awardsByMediaId.put(existing.id(), ratingEnrichment.awardsText());
                }
            }
        }
        if (!enriched.isEmpty()) {
            mediaItemRepository.upsertAuthoritative(enriched);
            if (enrichmentRepository != null) {
                for (Map.Entry<MediaId, String> entry : awardsByMediaId.entrySet()) {
                    enrichmentRepository.saveOmdbAwards(entry.getKey(), entry.getValue());
                }
            }
        }
        return enriched.size();
    }

    private List<MediaItem> filterOutExisting(List<MediaItem> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Long> tmdbIds = candidates.stream()
                .map(MediaItem::tmdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<ImdbId> imdbIds = candidates.stream()
                .map(MediaItem::imdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Set<TmdbMediaKey> knownTmdbKeys = new HashSet<>();
        if (!tmdbIds.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByTmdbIds(tmdbIds)) {
                if (item.tmdbId() != null && item.mediaType() != null) {
                    knownTmdbKeys.add(new TmdbMediaKey(item.tmdbId(), item.mediaType()));
                }
            }
        }

        Set<ImdbId> knownImdbIds = new HashSet<>();
        if (!imdbIds.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByImdbIds(imdbIds)) {
                if (item.imdbId() != null) {
                    knownImdbIds.add(item.imdbId());
                }
            }
        }

        List<MediaItem> fresh = new ArrayList<>();
        Set<TmdbMediaKey> seenBatchTmdb = new HashSet<>();
        Set<ImdbId> seenBatchImdb = new HashSet<>();
        for (MediaItem candidate : candidates) {
            if (candidate.tmdbId() != null && candidate.mediaType() != null) {
                TmdbMediaKey tmdbKey = new TmdbMediaKey(candidate.tmdbId(), candidate.mediaType());
                if (knownTmdbKeys.contains(tmdbKey) || !seenBatchTmdb.add(tmdbKey)) {
                    continue;
                }
            }
            if (candidate.imdbId() != null
                    && (knownImdbIds.contains(candidate.imdbId()) || !seenBatchImdb.add(candidate.imdbId()))) {
                continue;
            }
            fresh.add(candidate);
        }
        return fresh;
    }

    private static MediaItem mergeAuthoritative(MediaItem existing, MediaItem fetched, boolean includeTmdbId) {
        Long resolvedTmdbId = includeTmdbId && fetched.tmdbId() != null
                ? fetched.tmdbId()
                : existing.tmdbId();
        return MediaItem.builder(existing.id(), fetched.title(), fetched.mediaType())
                .imdbId(existing.imdbId() != null ? existing.imdbId() : fetched.imdbId())
                .tmdbId(resolvedTmdbId)
                .originalTitle(fetched.originalTitle() != null ? fetched.originalTitle() : existing.originalTitle())
                .director(fetched.director() != null && !fetched.director().isBlank() ? fetched.director() : existing.director())
                .releaseYear(fetched.releaseYear() != null ? fetched.releaseYear() : existing.releaseYear())
                .imdbRating(fetched.imdbRating() != null ? fetched.imdbRating() : existing.imdbRating())
                .imdbVotes(fetched.imdbVotes() != null ? fetched.imdbVotes() : existing.imdbVotes())
                .tmdbRating(fetched.tmdbRating() != null ? fetched.tmdbRating() : existing.tmdbRating())
                .tmdbVotes(fetched.tmdbVotes() != null ? fetched.tmdbVotes() : existing.tmdbVotes())
                .rtCriticScore(fetched.rtCriticScore() != null ? fetched.rtCriticScore() : existing.rtCriticScore())
                .metacriticScore(fetched.metacriticScore() != null ? fetched.metacriticScore() : existing.metacriticScore())
                .runtimeMinutes(fetched.runtimeMinutes() != null ? fetched.runtimeMinutes() : existing.runtimeMinutes())
                .posterPath(fetched.posterPath() != null ? fetched.posterPath() : existing.posterPath())
                .originalLanguage(fetched.originalLanguage() != null ? fetched.originalLanguage() : existing.originalLanguage())
                .originCountry(fetched.originCountry() != null ? fetched.originCountry() : existing.originCountry())
                .rated(fetched.rated() != null ? fetched.rated() : existing.rated())
                .overview(fetched.overview() != null ? fetched.overview() : existing.overview())
                .imdbUrl(existing.imdbUrl() != null ? existing.imdbUrl() : fetched.imdbUrl())
                .genres(fetched.genres().isEmpty() ? existing.genres() : fetched.genres())
                .source(MetadataSource.COMPOSITE)
                .omdbEnrichedAt(fetched.omdbEnrichedAt() != null ? fetched.omdbEnrichedAt() : existing.omdbEnrichedAt())
                .build();
    }

    private record TmdbMediaKey(long tmdbId, MediaType mediaType) {
    }

    private record BackfillMatch(MediaItem existing, MediaItem fetched, CatalogEnrichment enrichment) {
    }

    public record TmdbSyncReport(
            int backfilledCount,
            int discoveredCount
    ) {
    }

    public record SyncReport(
            int backfilledCount,
            int discoveredCount,
            int omdbEnrichedCount
    ) {
    }
}
