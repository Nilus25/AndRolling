package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.application.port.out.CatalogSyncStateRepository.SyncState;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MetadataSource;

import java.time.Clock;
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
    private final Clock clock;
    private final int maxCatalogItems;
    private final int discoveryMinVotes;
    private final Object syncLock = new Object();

    public SyncMediaCatalogUseCase(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogSyncStateRepository syncStateRepository,
            Clock clock,
            int maxCatalogItems,
            int discoveryMinVotes
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        this.catalogLookup = Objects.requireNonNull(catalogLookup, "catalogLookup must not be null");
        this.syncStateRepository = Objects.requireNonNull(syncStateRepository, "syncStateRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.maxCatalogItems = Math.max(0, maxCatalogItems);
        this.discoveryMinVotes = Math.max(0, discoveryMinVotes);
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
        List<MediaItem> candidates = mediaItemRepository.findItemsNeedingTmdbBackfill(DEFAULT_BACKFILL_BATCH_SIZE);
        if (candidates.isEmpty()) {
            return 0;
        }
        List<BackfillMatch> matches = new ArrayList<>();
        List<Long> candidateTmdbIds = new ArrayList<>();
        for (MediaItem existing : candidates) {
            if (existing.imdbId() == null) {
                continue;
            }
            LookupOutcome outcome = catalogLookup.lookupByImdbId(
                    existing.imdbId(),
                    existing.source() == MetadataSource.CSV ? existing.mediaType() : null
            );
            if (outcome instanceof LookupOutcome.Found found) {
                matches.add(new BackfillMatch(existing, found.item()));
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

        Map<Long, UUID> existingTmdbOwners = new HashMap<>();
        if (!candidateTmdbIds.isEmpty()) {
            for (MediaItem byTmdb : mediaItemRepository.findByTmdbIds(candidateTmdbIds)) {
                if (byTmdb.tmdbId() != null) {
                    existingTmdbOwners.put(byTmdb.tmdbId(), byTmdb.id().value());
                }
            }
        }

        Set<Long> claimedInBatch = new HashSet<>();
        List<MediaItem> updated = new ArrayList<>(matches.size());
        for (BackfillMatch match : matches) {
            Long tmdbId = match.fetched().tmdbId();
            boolean tmdbCollision = false;
            if (tmdbId != null) {
                UUID ownerId = existingTmdbOwners.get(tmdbId);
                if ((ownerId != null && !ownerId.equals(match.existing().id().value()))
                        || !claimedInBatch.add(tmdbId)) {
                    tmdbCollision = true;
                }
            }
            updated.add(mergeAuthoritative(match.existing(), match.fetched(), !tmdbCollision));
        }

        mediaItemRepository.upsertAuthoritative(updated);
        return updated.size();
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
        for (MediaItem existing : candidates) {
            Optional<MediaItem> updated = catalogLookup.enrichFromOmdb(existing);
            updated.ifPresent(enriched::add);
        }
        if (!enriched.isEmpty()) {
            mediaItemRepository.upsertAuthoritative(enriched);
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

        Set<Long> knownTmdbIds = new HashSet<>();
        if (!tmdbIds.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByTmdbIds(tmdbIds)) {
                if (item.tmdbId() != null) {
                    knownTmdbIds.add(item.tmdbId());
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
        Set<Long> seenBatchTmdb = new HashSet<>();
        Set<ImdbId> seenBatchImdb = new HashSet<>();
        for (MediaItem candidate : candidates) {
            if (candidate.tmdbId() != null
                    && (knownTmdbIds.contains(candidate.tmdbId()) || !seenBatchTmdb.add(candidate.tmdbId()))) {
                continue;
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
        return new MediaItem(
                existing.id(),
                existing.imdbId() != null ? existing.imdbId() : fetched.imdbId(),
                resolvedTmdbId,
                fetched.title(),
                fetched.originalTitle() != null ? fetched.originalTitle() : existing.originalTitle(),
                fetched.director() != null && !fetched.director().isBlank() ? fetched.director() : existing.director(),
                fetched.releaseYear() != null ? fetched.releaseYear() : existing.releaseYear(),
                fetched.imdbRating() != null ? fetched.imdbRating() : existing.imdbRating(),
                fetched.imdbVotes() != null ? fetched.imdbVotes() : existing.imdbVotes(),
                fetched.tmdbRating() != null ? fetched.tmdbRating() : existing.tmdbRating(),
                fetched.tmdbVotes() != null ? fetched.tmdbVotes() : existing.tmdbVotes(),
                fetched.rtCriticScore() != null ? fetched.rtCriticScore() : existing.rtCriticScore(),
                fetched.metacriticScore() != null ? fetched.metacriticScore() : existing.metacriticScore(),
                fetched.runtimeMinutes() != null ? fetched.runtimeMinutes() : existing.runtimeMinutes(),
                fetched.mediaType(),
                fetched.posterPath() != null ? fetched.posterPath() : existing.posterPath(),
                fetched.originalLanguage() != null ? fetched.originalLanguage() : existing.originalLanguage(),
                fetched.originCountry() != null ? fetched.originCountry() : existing.originCountry(),
                fetched.rated() != null ? fetched.rated() : existing.rated(),
                fetched.overview() != null ? fetched.overview() : existing.overview(),
                existing.imdbUrl() != null ? existing.imdbUrl() : fetched.imdbUrl(),
                fetched.genres().isEmpty() ? existing.genres() : fetched.genres(),
                MetadataSource.COMPOSITE,
                fetched.omdbEnrichedAt() != null ? fetched.omdbEnrichedAt() : existing.omdbEnrichedAt()
        );
    }

    private record BackfillMatch(MediaItem existing, MediaItem fetched) {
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
