package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogRatingEnrichmentPort.RatingEnrichment;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.CollectionDetails;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class ResolveTmdbMediaUseCase {
    private static final long FRANCHISE_TTL_DAYS = 180L;

    private final MediaItemRepository mediaItemRepository;
    private final MediaCatalogLookupPort catalogLookup;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
    private final GetMediaDetailsUseCase getMediaDetails;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ResolveTmdbMediaUseCase(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            GetMediaDetailsUseCase getMediaDetails,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        this.catalogLookup = Objects.requireNonNull(catalogLookup, "catalogLookup must not be null");
        this.enrichmentRepository = Objects.requireNonNull(enrichmentRepository, "enrichmentRepository must not be null");
        this.getMediaDetails = Objects.requireNonNull(getMediaDetails, "getMediaDetails must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public MediaDetailsView execute(UserId actorId, long tmdbId, MediaType mediaType, RegionCode region) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        if (tmdbId <= 0) {
            throw new IllegalArgumentException("tmdbId must be positive");
        }
        MediaType effectiveType = normalizeType(mediaType);
        Instant now = clock.instant();

        Optional<MediaItem> existingOpt = mediaItemRepository.findByTmdbId(tmdbId, effectiveType);
        if (existingOpt.isPresent()) {
            MediaItem existing = existingOpt.get();
            boolean sameFamily = isTv(existing.mediaType()) == isTv(effectiveType);
            boolean fresh = existing.tmdbExpiresAt() != null && existing.tmdbExpiresAt().isAfter(now);
            if (sameFamily && fresh) {
                return getMediaDetails.execute(actorId, existing.id(), region)
                        .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + existing.id().value()));
            }
        }

        LookupOutcome outcome = catalogLookup.lookupByTmdbId(tmdbId, effectiveType);
        LookupOutcome.Found found = switch (outcome) {
            case LookupOutcome.Found f -> f;
            case LookupOutcome.NotFound ignored ->
                    throw new ResourceNotFoundException("TMDB media not found: " + tmdbId);
            case LookupOutcome.UnsupportedMediaType unsupported ->
                    throw new UnprocessableEntityException("Unsupported media type: " + unsupported.rawType());
            case LookupOutcome.RateLimited ignored ->
                    throw new IllegalStateException("TMDB rate limit exceeded; please retry shortly");
            case LookupOutcome.Unavailable unavailable ->
                    throw new IllegalStateException(unavailable.reason());
        };

        MediaItem fetchedItem = found.item();
        Optional<MediaItem> byImdb = existingOpt.isEmpty() && fetchedItem.imdbId() != null
                ? mediaItemRepository.findByImdbId(fetchedItem.imdbId())
                : Optional.empty();
        MediaItem existing = existingOpt.orElse(byImdb.orElse(null));

        MediaItem merged = existing == null
                ? fetchedItem
                : mergeWithExisting(existing, fetchedItem);

        Optional<RatingEnrichment> omdbOpt = (merged.omdbEnrichedAt() == null && merged.imdbId() != null)
                ? catalogLookup.enrichRatings(merged)
                : Optional.empty();

        MediaItem finalItem = omdbOpt.map(RatingEnrichment::item).orElse(merged);
        String omdbAwards = omdbOpt.map(RatingEnrichment::awardsText).orElse(null);

        CatalogEnrichment resolvedEnrichment = found.enrichment() == null
                ? null
                : resolveFranchise(found.enrichment(), existing, tmdbId, now);

        MediaId savedId = transactionPort.inTransaction(() -> {
            mediaItemRepository.upsertAuthoritative(List.of(finalItem));
            if (resolvedEnrichment != null) {
                enrichmentRepository.saveEnrichment(finalItem.id(), resolvedEnrichment);
            }
            if (omdbAwards != null && !omdbAwards.isBlank()) {
                enrichmentRepository.saveOmdbAwards(finalItem.id(), omdbAwards);
            }
            return finalItem.id();
        });

        return getMediaDetails.execute(actorId, savedId, region)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found after resolution: " + savedId.value()));
    }

    private CatalogEnrichment resolveFranchise(
            CatalogEnrichment enrichment,
            MediaItem existing,
            long tmdbId,
            Instant now
    ) {
        Franchise ref = enrichment.franchise();
        if (ref == null) {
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
        CollectionDetails details = fetched.get();
        Franchise franchise = new Franchise(
                details.collectionId(),
                details.name(),
                details.posterPath(),
                details.totalParts(),
                now,
                now.plus(FRANCHISE_TTL_DAYS, ChronoUnit.DAYS)
        );
        enrichmentRepository.saveFranchise(franchise);
        int index = details.orderedMovieIds().indexOf(tmdbId);
        Integer position = index >= 0 ? index + 1 : currentPart;
        return enrichment.withFranchise(franchise, position);
    }

    private static MediaItem mergeWithExisting(MediaItem existing, MediaItem fetched) {
        return new MediaItem(
                existing.id(),
                existing.imdbId() != null ? existing.imdbId() : fetched.imdbId(),
                fetched.tmdbId() != null ? fetched.tmdbId() : existing.tmdbId(),
                fetched.title(),
                fetched.originalTitle() != null ? fetched.originalTitle() : existing.originalTitle(),
                fetched.director() != null && !fetched.director().isBlank() ? fetched.director() : existing.director(),
                fetched.releaseYear() != null ? fetched.releaseYear() : existing.releaseYear(),
                existing.imdbRating(),
                existing.imdbVotes(),
                fetched.tmdbRating() != null ? fetched.tmdbRating() : existing.tmdbRating(),
                fetched.tmdbVotes() != null ? fetched.tmdbVotes() : existing.tmdbVotes(),
                existing.rtCriticScore(),
                existing.metacriticScore(),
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
                existing.omdbEnrichedAt(),
                existing.appRating(),
                existing.appRatingCount(),
                fetched.backdropPath() != null ? fetched.backdropPath() : existing.backdropPath(),
                fetched.tagline() != null ? fetched.tagline() : existing.tagline(),
                fetched.trailer() != null ? fetched.trailer() : existing.trailer(),
                fetched.popularity() != null ? fetched.popularity() : existing.popularity(),
                fetched.seriesRun() != null ? fetched.seriesRun() : existing.seriesRun(),
                existing.awardsText(),
                fetched.franchise() != null ? fetched.franchise() : existing.franchise(),
                fetched.tmdbEnrichedAt(),
                fetched.tmdbExpiresAt()
        );
    }

    private static MediaType normalizeType(MediaType mediaType) {
        if (mediaType == null) {
            return MediaType.MOVIE;
        }
        if (isTv(mediaType)) {
            return MediaType.TV_SERIES;
        }
        return MediaType.MOVIE;
    }

    private static boolean isTv(MediaType mediaType) {
        return mediaType == MediaType.TV_SERIES || mediaType == MediaType.TV_MINI_SERIES;
    }
}
