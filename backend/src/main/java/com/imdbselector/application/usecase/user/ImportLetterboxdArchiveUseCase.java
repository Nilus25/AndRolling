package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.AsyncCatalogResolutionExecutor;
import com.imdbselector.application.port.out.AsyncCatalogResolutionExecutor.RatePermit;
import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchOutcome;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdFilmEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdRatingEntry;
import com.imdbselector.application.port.out.LetterboxdLinkResolverPort;
import com.imdbselector.application.port.out.LetterboxdLinkResolverPort.ResolveOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService.PersonalDataSummary;
import com.imdbselector.application.usecase.user.LetterboxdImportJobStatus.Phase;
import com.imdbselector.application.usecase.user.LetterboxdImportPreview.DetectedList;
import com.imdbselector.application.usecase.user.LetterboxdImportReport.UnresolvedTitle;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.CanonicalFilm;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.MergedLogsResult;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.MergedReviewLog;
import com.imdbselector.application.usecase.user.LetterboxdWatchlistApplier.WatchlistApplyCounts;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.UserId;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

public final class ImportLetterboxdArchiveUseCase {
    public static final int DEFAULT_MAX_TMDB_LOOKUPS = 3_000;
    public static final int DEFAULT_MAX_BOXDIT_LOOKUPS = 300;
    public static final int DEFAULT_TMDB_PER_SECOND = 20;
    public static final int DEFAULT_BOXDIT_PER_SECOND = 2;
    public static final int DEFAULT_MAX_UNIQUE_TITLES = 10_000;

    private static final int CATALOG_PERSIST_BATCH_SIZE = 50;
    private static final int TMDB_WORKERS = 6;
    private static final int BOXDIT_CIRCUIT_BREAKER_THRESHOLD = 3;

    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
    private final ReviewRepository reviewRepository;
    private final LetterboxdWatchlistApplier watchlistApplier;
    private final LetterboxdArchiveParserPort archiveParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final LetterboxdLinkResolverPort linkResolver;
    private final AsyncCatalogResolutionExecutor asyncExecutor;
    private final TransactionPort txManager;
    private final LetterboxdImportJobRegistry jobRegistry;
    private final Clock clock;
    private final int maxTmdbLookups;
    private final int maxBoxdItLookups;
    private final int tmdbPerSecond;
    private final int boxdItPerSecond;

    public ImportLetterboxdArchiveUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            ReviewRepository reviewRepository,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            LetterboxdArchiveParserPort archiveParser,
            MediaCatalogLookupPort catalogLookup,
            LetterboxdLinkResolverPort linkResolver,
            TransactionPort txManager,
            LetterboxdImportJobRegistry jobRegistry,
            Clock clock
    ) {
        this(
                userRepository,
                mediaItemRepository,
                enrichmentRepository,
                reviewRepository,
                watchlistRepository,
                tagRepository,
                archiveParser,
                catalogLookup,
                linkResolver,
                null,
                txManager,
                jobRegistry,
                clock,
                DEFAULT_MAX_TMDB_LOOKUPS,
                DEFAULT_MAX_BOXDIT_LOOKUPS,
                DEFAULT_TMDB_PER_SECOND,
                DEFAULT_BOXDIT_PER_SECOND
        );
    }

    public ImportLetterboxdArchiveUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            ReviewRepository reviewRepository,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            LetterboxdArchiveParserPort archiveParser,
            MediaCatalogLookupPort catalogLookup,
            LetterboxdLinkResolverPort linkResolver,
            TransactionPort txManager,
            LetterboxdImportJobRegistry jobRegistry,
            Clock clock,
            int maxTmdbLookups,
            int maxBoxdItLookups,
            int tmdbPerSecond,
            int boxdItPerSecond
    ) {
        this(
                userRepository,
                mediaItemRepository,
                enrichmentRepository,
                reviewRepository,
                watchlistRepository,
                tagRepository,
                archiveParser,
                catalogLookup,
                linkResolver,
                null,
                txManager,
                jobRegistry,
                clock,
                maxTmdbLookups,
                maxBoxdItLookups,
                tmdbPerSecond,
                boxdItPerSecond
        );
    }

    public ImportLetterboxdArchiveUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            ReviewRepository reviewRepository,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            LetterboxdArchiveParserPort archiveParser,
            MediaCatalogLookupPort catalogLookup,
            LetterboxdLinkResolverPort linkResolver,
            AsyncCatalogResolutionExecutor asyncExecutor,
            TransactionPort txManager,
            LetterboxdImportJobRegistry jobRegistry,
            Clock clock,
            int maxTmdbLookups,
            int maxBoxdItLookups,
            int tmdbPerSecond,
            int boxdItPerSecond
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.enrichmentRepository = enrichmentRepository;
        this.reviewRepository = reviewRepository;
        Objects.requireNonNull(watchlistRepository);
        this.watchlistApplier = new LetterboxdWatchlistApplier(watchlistRepository, tagRepository);
        this.archiveParser = Objects.requireNonNull(archiveParser);
        this.catalogLookup = catalogLookup;
        this.linkResolver = linkResolver;
        this.asyncExecutor = asyncExecutor == null ? sequentialExecutor() : asyncExecutor;
        this.txManager = Objects.requireNonNull(txManager);
        this.jobRegistry = Objects.requireNonNull(jobRegistry);
        this.clock = Objects.requireNonNull(clock);
        this.maxTmdbLookups = Math.max(0, maxTmdbLookups);
        this.maxBoxdItLookups = Math.max(0, maxBoxdItLookups);
        this.tmdbPerSecond = Math.max(1, tmdbPerSecond);
        this.boxdItPerSecond = Math.max(1, boxdItPerSecond);
    }

    public LetterboxdImportPreview preview(
            UserId actorId,
            InputStream zipStream,
            LetterboxdImportOptions requestedOptions
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        requireUserExists(actorId);
        LetterboxdImportOptions options = requestedOptions == null ? LetterboxdImportOptions.defaults() : requestedOptions;
        LetterboxdArchive archive = archiveParser.parse(zipStream);

        Map<String, CanonicalFilm> canonical = LetterboxdTitleMatcher.collectSelectedCanonicalFilms(archive, options);
        Set<String> lowerTitles = LetterboxdTitleMatcher.collectLookupLowerTitles(canonical.values());
        List<MediaItem> localItems = mediaItemRepository.findByLowerTitles(lowerTitles);
        Map<String, List<MediaItem>> byNormalized = LetterboxdTitleMatcher.indexCatalogItems(localItems);

        int matched = 0;
        int missing = 0;
        for (CanonicalFilm film : canonical.values()) {
            if (LetterboxdTitleMatcher.pickBestLocalMatch(film, byNormalized) != null) {
                matched++;
            } else {
                missing++;
            }
        }

        List<DetectedList> detectedLists = archive.lists().stream()
                .map(list -> new DetectedList(list.slug(), list.name(), list.items().size(), list.tags()))
                .toList();

        int orphanedCount = archive.orphanedDiary().size() + archive.orphanedReviews().size();
        return new LetterboxdImportPreview(
                archive.watched().size(),
                archive.ratings().size(),
                archive.diary().size(),
                archive.reviews().size(),
                archive.watchlist().size(),
                orphanedCount,
                detectedLists,
                canonical.size(),
                matched,
                missing,
                maxTmdbLookups,
                archive.warnings()
        );
    }

    public LetterboxdImportJobStatus startImport(
            UserId actorId,
            byte[] zipBytes,
            LetterboxdImportOptions requestedOptions
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(zipBytes, "zipBytes must not be null");
        requireUserExists(actorId);

        LetterboxdImportOptions options = requestedOptions == null ? LetterboxdImportOptions.defaults() : requestedOptions;
        LetterboxdArchive archive = archiveParser.parse(new ByteArrayInputStream(zipBytes));
        Map<String, CanonicalFilm> canonical = LetterboxdTitleMatcher.collectSelectedCanonicalFilms(archive, options);
        if (canonical.size() > DEFAULT_MAX_UNIQUE_TITLES) {
            throw new IllegalArgumentException("Archive exceeds maximum unique title limit of " + DEFAULT_MAX_UNIQUE_TITLES);
        }

        return jobRegistry.enqueue(actorId, canonical.size(), handle -> executeJob(actorId, archive, canonical, options, handle));
    }

    public Optional<LetterboxdImportJobStatus> getJobStatus(UserId actorId, UUID jobId) {
        return jobRegistry.findJob(actorId, jobId);
    }

    public Optional<LetterboxdImportJobStatus> getActiveJob(UserId actorId) {
        return jobRegistry.findActiveJob(actorId);
    }

    private void executeJob(
            UserId actorId,
            LetterboxdArchive archive,
            Map<String, CanonicalFilm> canonical,
            LetterboxdImportOptions options,
            LetterboxdImportJobRegistry.JobHandle handle
    ) {
        handle.updateProgress(Phase.RESOLVING_TITLES, 0, canonical.size(), "Matching local catalog");

        Set<String> lowerTitles = LetterboxdTitleMatcher.collectLookupLowerTitles(canonical.values());
        List<MediaItem> localCandidates = mediaItemRepository.findByLowerTitles(lowerTitles);
        Map<String, List<MediaItem>> byNormalized = LetterboxdTitleMatcher.indexCatalogItems(localCandidates);

        Map<String, MediaItem> resolvedByFilmKey = new LinkedHashMap<>();
        List<CanonicalFilm> missingFilms = new ArrayList<>();
        for (CanonicalFilm film : canonical.values()) {
            MediaItem local = LetterboxdTitleMatcher.pickBestLocalMatch(film, byNormalized);
            if (local != null) {
                resolvedByFilmKey.put(film.key(), local);
            } else {
                missingFilms.add(film);
            }
        }
        int matchedInCatalog = resolvedByFilmKey.size();
        handle.updateProgress(
                Phase.RESOLVING_TITLES,
                matchedInCatalog,
                canonical.size(),
                missingFilms.isEmpty() ? "Matched all titles locally" : "Resolving missing titles"
        );

        ResolutionBatchStats externalStats = resolveMissingFilms(
                missingFilms,
                canonical.size(),
                matchedInCatalog,
                resolvedByFilmKey,
                handle
        );

        handle.updateProgress(Phase.APPLYING_ACTIVITY, canonical.size(), canonical.size(), "Applying activity and lists");
        MergedLogsResult mergedLogs = options.importDiaryAndReviews()
                ? LetterboxdTitleMatcher.mergeDiaryAndReviews(archive, options.includeOrphaned())
                : new MergedLogsResult(List.of(), 0);

        PersonalActivityBatch personalBatch = buildPersonalEntries(archive, options, mergedLogs.logs(), resolvedByFilmKey);

        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        TxImportCounts txCounts = txManager.inTransaction(() -> {
            PersonalDataSummary personalSummary = PersonalActivityImportService.apply(
                    userRepository,
                    reviewRepository,
                    actorId,
                    personalBatch.entries(),
                    personalBatch.resolvedByEntry(),
                    !personalBatch.entries().isEmpty(),
                    options.overwriteConflicts(),
                    false,
                    now,
                    today
            );

            handle.updateProgress(Phase.CREATING_WATCHLISTS, canonical.size(), canonical.size(), "Saving watchlists");
            WatchlistApplyCounts watchlistCounts = watchlistApplier.applyWatchlists(
                    actorId, archive, options, resolvedByFilmKey, now);
            return new TxImportCounts(personalSummary, watchlistCounts);
        });

        LetterboxdImportReport report = new LetterboxdImportReport(
                matchedInCatalog,
                externalStats.newlyCataloged,
                externalStats.resolvedViaBoxdIt,
                txCounts.personalSummary.seenAdded(),
                txCounts.personalSummary.ratingsAdded(),
                txCounts.personalSummary.ratingsUpdated(),
                txCounts.personalSummary.reviewsAdded(),
                txCounts.personalSummary.reviewsSkippedAsDuplicate(),
                mergedLogs.truncatedCount(),
                txCounts.watchlistCounts.created(),
                txCounts.watchlistCounts.updated(),
                txCounts.watchlistCounts.itemsLinked(),
                externalStats.unresolvedTitles,
                archive.warnings()
        );
        handle.complete(report);
    }

    private ResolutionBatchStats resolveMissingFilms(
            List<CanonicalFilm> missingFilms,
            int totalTitles,
            int alreadyProcessed,
            Map<String, MediaItem> resolvedByFilmKey,
            LetterboxdImportJobRegistry.JobHandle handle
    ) {
        if (missingFilms.isEmpty()) {
            return new ResolutionBatchStats(0, 0, List.of());
        }
        RatePermit tmdbPacer = asyncExecutor.createRatePermit(tmdbPerSecond);
        RatePermit boxdItPacer = asyncExecutor.createRatePermit(boxdItPerSecond);
        AtomicInteger tmdbAttempted = new AtomicInteger(0);
        AtomicInteger boxdItAttempted = new AtomicInteger(0);
        AtomicInteger boxdItConsecutiveFailures = new AtomicInteger(0);
        AtomicInteger processedCounter = new AtomicInteger(alreadyProcessed);
        CatalogBatchPersister batchPersister = new CatalogBatchPersister(mediaItemRepository, enrichmentRepository);

        List<ExternalResolveOutcome> outcomes = asyncExecutor.runConcurrentBatch(
                missingFilms,
                TMDB_WORKERS,
                "letterboxd-resolve-worker",
                film -> {
                    ExternalResolveOutcome outcome = resolveSingleExternal(
                            film, tmdbPacer, boxdItPacer, tmdbAttempted, boxdItAttempted, boxdItConsecutiveFailures);
                    if (outcome instanceof ExternalResolveOutcome.Cataloged cataloged) {
                        batchPersister.enqueue(cataloged.item(), cataloged.enrichment());
                    }
                    int done = processedCounter.incrementAndGet();
                    if (done % 10 == 0 || done == totalTitles) {
                        handle.updateProgress(
                                Phase.RESOLVING_TITLES,
                                done,
                                totalTitles,
                                "Resolving titles (" + done + " / " + totalTitles + ")"
                        );
                    }
                    return outcome;
                }
        );
        batchPersister.flushRemaining();

        int newlyCataloged = 0;
        int resolvedViaBoxdIt = 0;
        List<UnresolvedTitle> unresolved = new ArrayList<>();

        for (ExternalResolveOutcome outcome : outcomes) {
            switch (outcome) {
                case ExternalResolveOutcome.Existing existing -> {
                    resolvedByFilmKey.put(existing.film().key(), existing.item());
                    if (existing.viaBoxdIt()) {
                        resolvedViaBoxdIt++;
                    }
                }
                case ExternalResolveOutcome.Cataloged cataloged -> {
                    MediaItem canonical = batchPersister.canonicalItemFor(cataloged.item());
                    resolvedByFilmKey.put(cataloged.film().key(), canonical);
                    if (canonical.id().equals(cataloged.item().id())) {
                        newlyCataloged++;
                    }
                    if (cataloged.viaBoxdIt()) {
                        resolvedViaBoxdIt++;
                    }
                }
                case ExternalResolveOutcome.Failed failed -> unresolved.add(new UnresolvedTitle(
                        failed.film().title(),
                        failed.film().releaseYear(),
                        failed.failureReason()
                ));
            }
        }
        return new ResolutionBatchStats(newlyCataloged, resolvedViaBoxdIt, List.copyOf(unresolved));
    }

    private ExternalResolveOutcome resolveSingleExternal(
            CanonicalFilm film,
            RatePermit tmdbPacer,
            RatePermit boxdItPacer,
            AtomicInteger tmdbAttempted,
            AtomicInteger boxdItAttempted,
            AtomicInteger boxdItConsecutiveFailures
    ) {
        if (catalogLookup == null) {
            return new ExternalResolveOutcome.Failed(film, "PROVIDER_UNAVAILABLE");
        }
        if (tmdbAttempted.get() >= maxTmdbLookups) {
            return new ExternalResolveOutcome.Failed(film, "LOOKUP_CAP_REACHED");
        }

        if (film.title() != null && !film.title().isBlank()) {
            ExternalResolveOutcome tmdbSearchOutcome = tryTmdbSearch(film, tmdbPacer, tmdbAttempted);
            if (tmdbSearchOutcome != null) {
                return tmdbSearchOutcome;
            }
        }

        if (linkResolver != null
                && film.filmUri() != null
                && !film.filmUri().isBlank()
                && boxdItConsecutiveFailures.get() < BOXDIT_CIRCUIT_BREAKER_THRESHOLD
                && incrementWithinCap(boxdItAttempted, maxBoxdItLookups)) {
            boxdItPacer.acquire();
            ResolveOutcome uriOutcome = linkResolver.resolve(film.filmUri());
            if (uriOutcome instanceof ResolveOutcome.Resolved resolved) {
                boxdItConsecutiveFailures.set(0);
                ExternalResolveOutcome byId = resolveFromBoxdItIdentifiers(film, resolved, tmdbPacer, tmdbAttempted);
                if (byId != null) {
                    return byId;
                }
            } else if (uriOutcome instanceof ResolveOutcome.RateLimited
                    || uriOutcome instanceof ResolveOutcome.Unavailable) {
                boxdItConsecutiveFailures.incrementAndGet();
            }
        }

        return new ExternalResolveOutcome.Failed(
                film, tmdbAttempted.get() >= maxTmdbLookups ? "LOOKUP_CAP_REACHED" : "NOT_FOUND");
    }

    private ExternalResolveOutcome tryTmdbSearch(
            CanonicalFilm film,
            RatePermit tmdbPacer,
            AtomicInteger tmdbAttempted
    ) {
        if (!incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            return new ExternalResolveOutcome.Failed(film, "LOOKUP_CAP_REACHED");
        }
        tmdbPacer.acquire();
        SearchOutcome movieOutcome = searchWithRateLimitRetry(film.title(), film.releaseYear(), SearchScope.MOVIES, tmdbPacer);
        CatalogSearchHit match = pickBestSearchHit(film, movieOutcome);
        if (match == null && incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            tmdbPacer.acquire();
            SearchOutcome tvOutcome = searchWithRateLimitRetry(film.title(), film.releaseYear(), SearchScope.SERIES, tmdbPacer);
            match = pickBestSearchHit(film, tvOutcome);
        }
        if (match == null) {
            String stripped = LetterboxdTitleMatcher.stripParenthetical(film.title());
            if (!stripped.equals(film.title()) && incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                SearchOutcome strippedOutcome = searchWithRateLimitRetry(stripped, film.releaseYear(), SearchScope.ALL, tmdbPacer);
                match = pickBestSearchHit(film, strippedOutcome);
            }
        }
        if (match == null) {
            return null;
        }
        Optional<MediaItem> existing = mediaItemRepository.findByTmdbId(match.externalId(), match.mediaType());
        if (existing.isPresent()) {
            return new ExternalResolveOutcome.Existing(film, existing.get(), false);
        }
        if (!incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            return new ExternalResolveOutcome.Failed(film, "LOOKUP_CAP_REACHED");
        }
        tmdbPacer.acquire();
        LookupOutcome details = catalogLookup.lookupByTmdbId(match.externalId(), match.mediaType());
        if (details instanceof LookupOutcome.Found found) {
            if (found.item().imdbId() != null) {
                Optional<MediaItem> existingByImdb = mediaItemRepository.findByImdbId(found.item().imdbId());
                if (existingByImdb.isPresent()) {
                    return new ExternalResolveOutcome.Existing(film, existingByImdb.get(), false);
                }
            }
            return new ExternalResolveOutcome.Cataloged(film, found.item(), found.enrichment(), false);
        }
        return null;
    }

    private ExternalResolveOutcome resolveFromBoxdItIdentifiers(
            CanonicalFilm film,
            ResolveOutcome.Resolved resolved,
            RatePermit tmdbPacer,
            AtomicInteger tmdbAttempted
    ) {
        if (resolved.tmdbId() != null) {
            Optional<MediaItem> existing = mediaItemRepository.findByTmdbId(resolved.tmdbId(), resolved.mediaType());
            if (existing.isPresent()) {
                return new ExternalResolveOutcome.Existing(film, existing.get(), true);
            }
            if (incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                MediaType type = resolved.mediaType() == null ? MediaType.MOVIE : resolved.mediaType();
                LookupOutcome outcome = catalogLookup.lookupByTmdbId(resolved.tmdbId(), type);
                if (outcome instanceof LookupOutcome.Found found) {
                    return new ExternalResolveOutcome.Cataloged(film, found.item(), found.enrichment(), true);
                }
            }
        }
        if (resolved.imdbId() != null) {
            Optional<MediaItem> existing = mediaItemRepository.findByImdbId(resolved.imdbId());
            if (existing.isPresent()) {
                return new ExternalResolveOutcome.Existing(film, existing.get(), true);
            }
            if (incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                LookupOutcome outcome = catalogLookup.lookupPrimaryByImdbId(resolved.imdbId(), resolved.mediaType());
                if (outcome instanceof LookupOutcome.Found found) {
                    return new ExternalResolveOutcome.Cataloged(film, found.item(), found.enrichment(), true);
                }
            }
        }
        return null;
    }

    private SearchOutcome searchWithRateLimitRetry(
            String query,
            Integer releaseYear,
            SearchScope scope,
            RatePermit tmdbPacer
    ) {
        SearchOutcome first = catalogLookup.searchByTitleAndYear(query, releaseYear, scope, 8);
        if (first instanceof SearchOutcome.RateLimited rateLimited) {
            tmdbPacer.pauseSeconds(rateLimited.retryAfterSeconds());
            return catalogLookup.searchByTitleAndYear(query, releaseYear, scope, 8);
        }
        return first;
    }

    private static CatalogSearchHit pickBestSearchHit(CanonicalFilm film, SearchOutcome outcome) {
        if (!(outcome instanceof SearchOutcome.Hits hitsResponse)) {
            return null;
        }
        List<CatalogSearchHit> hits = hitsResponse.hits();
        if (hits == null || hits.isEmpty()) {
            return null;
        }
        CatalogSearchHit fallback = null;
        for (CatalogSearchHit hit : hits) {
            if (hit == null || hit.externalId() <= 0 || hit.mediaType() == null) {
                continue;
            }
            if (film.releaseYear() != null && hit.releaseYear() != null
                    && Math.abs(hit.releaseYear() - film.releaseYear()) > 1) {
                continue;
            }
            if (LetterboxdTitleMatcher.isAcceptableTmdbHitTitle(film.title(), hit.title(), hit.originalTitle())) {
                if (film.releaseYear() != null && hit.releaseYear() != null
                        && hit.releaseYear().equals(film.releaseYear())) {
                    return hit;
                }
                if (fallback == null) {
                    fallback = hit;
                }
            }
        }
        if (fallback != null) {
            return fallback;
        }
        if (hits.size() == 1 && film.releaseYear() != null) {
            CatalogSearchHit single = hits.getFirst();
            if (single.releaseYear() != null && single.releaseYear().equals(film.releaseYear())) {
                return single;
            }
        }
        return null;
    }

    private static final class CatalogBatchPersister {
        private final MediaItemRepository mediaItemRepository;
        private final CatalogEnrichmentRepositoryPort enrichmentRepository;
        private final List<MediaItem> pendingItems = new ArrayList<>();
        private final Map<MediaId, CatalogEnrichment> pendingEnrichments = new LinkedHashMap<>();
        private final Map<MediaId, MediaItem> canonicalByRequestedId = new ConcurrentHashMap<>();

        private CatalogBatchPersister(
                MediaItemRepository mediaItemRepository,
                CatalogEnrichmentRepositoryPort enrichmentRepository
        ) {
            this.mediaItemRepository = mediaItemRepository;
            this.enrichmentRepository = enrichmentRepository;
        }

        private MediaItem canonicalItemFor(MediaItem requested) {
            return canonicalByRequestedId.getOrDefault(requested.id(), requested);
        }

        private void enqueue(MediaItem item, CatalogEnrichment enrichment) {
            List<MediaItem> toFlush = null;
            Map<MediaId, CatalogEnrichment> enrichmentsToFlush = null;
            synchronized (this) {
                pendingItems.add(item);
                if (enrichment != null) {
                    pendingEnrichments.putIfAbsent(item.id(), enrichment);
                }
                if (pendingItems.size() >= CATALOG_PERSIST_BATCH_SIZE) {
                    toFlush = List.copyOf(pendingItems);
                    enrichmentsToFlush = new LinkedHashMap<>(pendingEnrichments);
                    pendingItems.clear();
                    pendingEnrichments.clear();
                }
            }
            if (toFlush != null) {
                writeBatch(toFlush, enrichmentsToFlush);
            }
        }

        private void flushRemaining() {
            List<MediaItem> toFlush;
            Map<MediaId, CatalogEnrichment> enrichmentsToFlush;
            synchronized (this) {
                if (pendingItems.isEmpty()) {
                    return;
                }
                toFlush = List.copyOf(pendingItems);
                enrichmentsToFlush = new LinkedHashMap<>(pendingEnrichments);
                pendingItems.clear();
                pendingEnrichments.clear();
            }
            writeBatch(toFlush, enrichmentsToFlush);
        }

        private void writeBatch(List<MediaItem> items, Map<MediaId, CatalogEnrichment> enrichments) {
            Map<MediaId, MediaItem> resolved = CatalogMediaResolution.persistMissingAndResolveCanonical(
                    mediaItemRepository,
                    enrichmentRepository,
                    items,
                    enrichments
            );
            canonicalByRequestedId.putAll(resolved);
        }
    }

    private PersonalActivityBatch buildPersonalEntries(
            LetterboxdArchive archive,
            LetterboxdImportOptions options,
            List<MergedReviewLog> mergedLogs,
            Map<String, MediaItem> resolvedByFilmKey
    ) {
        List<CsvWatchlistEntry> entries = new ArrayList<>();
        Map<CsvWatchlistEntry, MediaItem> resolvedByEntry = new LinkedHashMap<>();
        if (options.importDiaryAndReviews()) {
            for (MergedReviewLog log : mergedLogs) {
                MediaItem resolved = resolvedByFilmKey.get(log.filmKey());
                if (resolved == null) {
                    continue;
                }
                CsvWatchlistEntry entry = toResolvedEntry(
                        resolved,
                        log.title(),
                        log.releaseYear(),
                        ProgressStatus.SEEN,
                        log.scaledRating(),
                        log.watchedDate(),
                        log.reviewText()
                );
                entries.add(entry);
                resolvedByEntry.put(entry, resolved);
            }
        }
        if (options.importRatings()) {
            for (LetterboxdRatingEntry rating : archive.ratings()) {
                String key = LetterboxdTitleMatcher.canonicalKey(
                        rating.title(), rating.releaseYear(), rating.letterboxdUri());
                MediaItem resolved = resolvedByFilmKey.get(key);
                if (resolved == null) {
                    continue;
                }
                CsvWatchlistEntry entry = toResolvedEntry(
                        resolved,
                        rating.title(),
                        rating.releaseYear(),
                        ProgressStatus.SEEN,
                        rating.scaledRating(),
                        null,
                        null
                );
                entries.add(entry);
                resolvedByEntry.put(entry, resolved);
            }
        }
        if (options.importWatched()) {
            for (LetterboxdFilmEntry watched : archive.watched()) {
                String key = LetterboxdTitleMatcher.canonicalKey(
                        watched.title(), watched.releaseYear(), watched.letterboxdUri());
                MediaItem resolved = resolvedByFilmKey.get(key);
                if (resolved == null) {
                    continue;
                }
                CsvWatchlistEntry entry = toResolvedEntry(
                        resolved,
                        watched.title(),
                        watched.releaseYear(),
                        ProgressStatus.SEEN,
                        null,
                        null,
                        null
                );
                entries.add(entry);
                resolvedByEntry.put(entry, resolved);
            }
        }
        return new PersonalActivityBatch(entries, resolvedByEntry);
    }

    private static CsvWatchlistEntry toResolvedEntry(
            MediaItem item,
            String title,
            Integer year,
            ProgressStatus status,
            Rating rating,
            LocalDate watchedAt,
            String note
    ) {
        return new CsvWatchlistEntry(
                item.imdbId(),
                item.tmdbId(),
                item.mediaType(),
                title,
                year,
                status,
                rating,
                watchedAt,
                note
        );
    }

    private static AsyncCatalogResolutionExecutor sequentialExecutor() {
        return new AsyncCatalogResolutionExecutor() {
            @Override
            public RatePermit createRatePermit(int requestsPerSecond) {
                return new RatePermit() {
                    @Override
                    public void acquire() {
                    }

                    @Override
                    public void pauseSeconds(int seconds) {
                    }
                };
            }

            @Override
            public <I, O> List<O> runConcurrentBatch(
                    List<I> inputs,
                    int maxWorkers,
                    String threadNamePrefix,
                    Function<I, O> task
            ) {
                List<O> results = new ArrayList<>(inputs.size());
                for (I input : inputs) {
                    results.add(task.apply(input));
                }
                return results;
            }
        };
    }

    private static boolean incrementWithinCap(AtomicInteger counter, int cap) {
        while (true) {
            int current = counter.get();
            if (current >= cap) {
                return false;
            }
            if (counter.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    private void requireUserExists(UserId actorId) {
        if (userRepository.findById(actorId).isEmpty()) {
            throw new ResourceNotFoundException("User not found: " + actorId.value());
        }
    }

    private record PersonalActivityBatch(
            List<CsvWatchlistEntry> entries,
            Map<CsvWatchlistEntry, MediaItem> resolvedByEntry
    ) {
    }

    private record ResolutionBatchStats(
            int newlyCataloged,
            int resolvedViaBoxdIt,
            List<UnresolvedTitle> unresolvedTitles
    ) {
    }

    private sealed interface ExternalResolveOutcome permits
            ExternalResolveOutcome.Existing,
            ExternalResolveOutcome.Cataloged,
            ExternalResolveOutcome.Failed {
        CanonicalFilm film();

        record Existing(CanonicalFilm film, MediaItem item, boolean viaBoxdIt)
                implements ExternalResolveOutcome {
        }

        record Cataloged(CanonicalFilm film, MediaItem item, CatalogEnrichment enrichment, boolean viaBoxdIt)
                implements ExternalResolveOutcome {
        }

        record Failed(CanonicalFilm film, String failureReason)
                implements ExternalResolveOutcome {
        }
    }

    private record TxImportCounts(PersonalDataSummary personalSummary, WatchlistApplyCounts watchlistCounts) {
    }
}
