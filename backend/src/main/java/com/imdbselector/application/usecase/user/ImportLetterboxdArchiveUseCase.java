package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdFilmEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdListExport;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdRatingEntry;
import com.imdbselector.application.port.out.LetterboxdLinkResolverPort;
import com.imdbselector.application.port.out.LetterboxdLinkResolverPort.ResolveOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.SearchOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.TmdbSearchHit;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier;
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier.PersonalDataSummary;
import com.imdbselector.application.usecase.user.LetterboxdImportJobStatus.Phase;
import com.imdbselector.application.usecase.user.LetterboxdImportPreview.DetectedList;
import com.imdbselector.application.usecase.user.LetterboxdImportReport.UnresolvedTitle;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.CanonicalFilm;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.MergedLogsResult;
import com.imdbselector.application.usecase.user.LetterboxdTitleMatcher.MergedReviewLog;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistName;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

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
    private final WatchlistRepository watchlistRepository;
    private final WatchlistTagRepository tagRepository;
    private final LetterboxdArchiveParserPort archiveParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final LetterboxdLinkResolverPort linkResolver;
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
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.enrichmentRepository = enrichmentRepository;
        this.reviewRepository = reviewRepository;
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.tagRepository = tagRepository;
        this.archiveParser = Objects.requireNonNull(archiveParser);
        this.catalogLookup = catalogLookup;
        this.linkResolver = linkResolver;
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

        List<CsvWatchlistEntry> personalEntries = buildPersonalEntries(archive, options, mergedLogs.logs(), resolvedByFilmKey);
        List<MediaItem> resolvedItems = List.copyOf(new LinkedHashSet<>(resolvedByFilmKey.values()));

        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        TxImportCounts txCounts = txManager.inTransaction(() -> {
            PersonalDataSummary personalSummary = CsvPersonalDataApplier.apply(
                    userRepository,
                    reviewRepository,
                    actorId,
                    personalEntries,
                    resolvedItems,
                    !personalEntries.isEmpty(),
                    options.overwriteConflicts(),
                    false,
                    now,
                    today
            );

            handle.updateProgress(Phase.CREATING_WATCHLISTS, canonical.size(), canonical.size(), "Saving watchlists");
            WatchlistApplyCounts watchlistCounts = applyWatchlists(actorId, archive, options, resolvedByFilmKey, now);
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
                txCounts.watchlistCounts.created,
                txCounts.watchlistCounts.updated,
                txCounts.watchlistCounts.itemsLinked,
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
        RatePacer tmdbPacer = new RatePacer(tmdbPerSecond);
        RatePacer boxdItPacer = new RatePacer(boxdItPerSecond);
        AtomicInteger tmdbAttempted = new AtomicInteger(0);
        AtomicInteger boxdItAttempted = new AtomicInteger(0);
        AtomicInteger boxdItConsecutiveFailures = new AtomicInteger(0);
        AtomicInteger processedCounter = new AtomicInteger(alreadyProcessed);
        CatalogBatchPersister batchPersister = new CatalogBatchPersister(mediaItemRepository, enrichmentRepository);

        List<ExternalResolveOutcome> outcomes = resolveConcurrently(
                missingFilms,
                totalTitles,
                tmdbPacer,
                boxdItPacer,
                tmdbAttempted,
                boxdItAttempted,
                boxdItConsecutiveFailures,
                processedCounter,
                batchPersister,
                handle
        );
        batchPersister.flushRemaining();

        int newlyCataloged = 0;
        int resolvedViaBoxdIt = 0;
        List<UnresolvedTitle> unresolved = new ArrayList<>();

        for (ExternalResolveOutcome outcome : outcomes) {
            if (outcome.item != null) {
                MediaItem canonical = batchPersister.canonicalItemFor(outcome.item);
                resolvedByFilmKey.put(outcome.film.key(), canonical);
                if (!outcome.alreadyInCatalog && canonical.id().equals(outcome.item.id())) {
                    newlyCataloged++;
                }
                if (outcome.viaBoxdIt) {
                    resolvedViaBoxdIt++;
                }
            } else {
                unresolved.add(new UnresolvedTitle(outcome.film.title(), outcome.film.releaseYear(), outcome.failureReason));
            }
        }
        return new ResolutionBatchStats(newlyCataloged, resolvedViaBoxdIt, List.copyOf(unresolved));
    }

    private List<ExternalResolveOutcome> resolveConcurrently(
            List<CanonicalFilm> missingFilms,
            int totalTitles,
            RatePacer tmdbPacer,
            RatePacer boxdItPacer,
            AtomicInteger tmdbAttempted,
            AtomicInteger boxdItAttempted,
            AtomicInteger boxdItConsecutiveFailures,
            AtomicInteger processedCounter,
            CatalogBatchPersister batchPersister,
            LetterboxdImportJobRegistry.JobHandle handle
    ) {
        int threads = Math.min(TMDB_WORKERS, Math.max(1, missingFilms.size()));
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "letterboxd-resolve-worker");
            t.setDaemon(true);
            return t;
        });
        try {
            List<CompletableFuture<ExternalResolveOutcome>> futures = new ArrayList<>(missingFilms.size());
            for (CanonicalFilm film : missingFilms) {
                futures.add(CompletableFuture.supplyAsync(() -> {
                    ExternalResolveOutcome outcome = resolveSingleExternal(
                            film, tmdbPacer, boxdItPacer, tmdbAttempted, boxdItAttempted, boxdItConsecutiveFailures);
                    if (outcome.item != null && !outcome.alreadyInCatalog) {
                        batchPersister.enqueue(outcome.item, outcome.enrichment);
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
                }, pool));
            }
            List<ExternalResolveOutcome> results = new ArrayList<>(futures.size());
            for (CompletableFuture<ExternalResolveOutcome> future : futures) {
                results.add(future.join());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private ExternalResolveOutcome resolveSingleExternal(
            CanonicalFilm film,
            RatePacer tmdbPacer,
            RatePacer boxdItPacer,
            AtomicInteger tmdbAttempted,
            AtomicInteger boxdItAttempted,
            AtomicInteger boxdItConsecutiveFailures
    ) {
        if (catalogLookup == null) {
            return ExternalResolveOutcome.failed(film, "PROVIDER_UNAVAILABLE");
        }
        if (tmdbAttempted.get() >= maxTmdbLookups) {
            return ExternalResolveOutcome.failed(film, "LOOKUP_CAP_REACHED");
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

        return ExternalResolveOutcome.failed(film, tmdbAttempted.get() >= maxTmdbLookups ? "LOOKUP_CAP_REACHED" : "NOT_FOUND");
    }

    private ExternalResolveOutcome tryTmdbSearch(
            CanonicalFilm film,
            RatePacer tmdbPacer,
            AtomicInteger tmdbAttempted
    ) {
        if (!incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            return ExternalResolveOutcome.failed(film, "LOOKUP_CAP_REACHED");
        }
        tmdbPacer.acquire();
        SearchOutcome movieOutcome = searchWithRateLimitRetry(film.title(), film.releaseYear(), true, false, tmdbPacer);
        TmdbSearchHit match = pickBestSearchHit(film, movieOutcome);
        if (match == null && incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            tmdbPacer.acquire();
            SearchOutcome tvOutcome = searchWithRateLimitRetry(film.title(), film.releaseYear(), false, true, tmdbPacer);
            match = pickBestSearchHit(film, tvOutcome);
        }
        if (match == null) {
            String stripped = LetterboxdTitleMatcher.stripParenthetical(film.title());
            if (!stripped.equals(film.title()) && incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                SearchOutcome strippedOutcome = searchWithRateLimitRetry(stripped, film.releaseYear(), true, true, tmdbPacer);
                match = pickBestSearchHit(film, strippedOutcome);
            }
        }
        if (match == null) {
            return null;
        }
        Optional<MediaItem> existing = mediaItemRepository.findByTmdbId(match.tmdbId(), match.mediaType());
        if (existing.isPresent()) {
            return ExternalResolveOutcome.existing(film, existing.get(), false);
        }
        if (!incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
            return ExternalResolveOutcome.failed(film, "LOOKUP_CAP_REACHED");
        }
        tmdbPacer.acquire();
        LookupOutcome details = catalogLookup.lookupByTmdbId(match.tmdbId(), match.mediaType());
        if (details instanceof LookupOutcome.Found found) {
            if (found.item().imdbId() != null) {
                Optional<MediaItem> existingByImdb = mediaItemRepository.findByImdbId(found.item().imdbId());
                if (existingByImdb.isPresent()) {
                    return ExternalResolveOutcome.existing(film, existingByImdb.get(), false);
                }
            }
            return ExternalResolveOutcome.cataloged(film, found.item(), found.enrichment(), false);
        }
        return null;
    }

    private ExternalResolveOutcome resolveFromBoxdItIdentifiers(
            CanonicalFilm film,
            ResolveOutcome.Resolved resolved,
            RatePacer tmdbPacer,
            AtomicInteger tmdbAttempted
    ) {
        if (resolved.tmdbId() != null) {
            Optional<MediaItem> existing = mediaItemRepository.findByTmdbId(resolved.tmdbId(), resolved.mediaType());
            if (existing.isPresent()) {
                return ExternalResolveOutcome.existing(film, existing.get(), true);
            }
            if (incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                MediaType type = resolved.mediaType() == null ? MediaType.MOVIE : resolved.mediaType();
                LookupOutcome outcome = catalogLookup.lookupByTmdbId(resolved.tmdbId(), type);
                if (outcome instanceof LookupOutcome.Found found) {
                    return ExternalResolveOutcome.cataloged(film, found.item(), found.enrichment(), true);
                }
            }
        }
        if (resolved.imdbId() != null) {
            Optional<MediaItem> existing = mediaItemRepository.findByImdbId(resolved.imdbId());
            if (existing.isPresent()) {
                return ExternalResolveOutcome.existing(film, existing.get(), true);
            }
            if (incrementWithinCap(tmdbAttempted, maxTmdbLookups)) {
                tmdbPacer.acquire();
                LookupOutcome outcome = catalogLookup.lookupByImdbIdWithoutOmdb(resolved.imdbId(), resolved.mediaType());
                if (outcome instanceof LookupOutcome.Found found) {
                    return ExternalResolveOutcome.cataloged(film, found.item(), found.enrichment(), true);
                }
            }
        }
        return null;
    }

    private SearchOutcome searchWithRateLimitRetry(
            String query,
            Integer releaseYear,
            boolean includeMovies,
            boolean includeTv,
            RatePacer tmdbPacer
    ) {
        SearchOutcome first = catalogLookup.searchByTitleAndYear(query, releaseYear, includeMovies, includeTv, 8);
        if (first instanceof SearchOutcome.RateLimited rateLimited) {
            tmdbPacer.pauseSeconds(rateLimited.retryAfterSeconds());
            return catalogLookup.searchByTitleAndYear(query, releaseYear, includeMovies, includeTv, 8);
        }
        return first;
    }

    private static TmdbSearchHit pickBestSearchHit(CanonicalFilm film, SearchOutcome outcome) {
        if (!(outcome instanceof SearchOutcome.Hits hitsResponse)) {
            return null;
        }
        List<TmdbSearchHit> hits = hitsResponse.hits();
        if (hits == null || hits.isEmpty()) {
            return null;
        }
        TmdbSearchHit fallback = null;
        for (TmdbSearchHit hit : hits) {
            if (hit == null || hit.tmdbId() <= 0 || hit.mediaType() == null) {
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
            TmdbSearchHit single = hits.getFirst();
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

    private List<CsvWatchlistEntry> buildPersonalEntries(
            LetterboxdArchive archive,
            LetterboxdImportOptions options,
            List<MergedReviewLog> mergedLogs,
            Map<String, MediaItem> resolvedByFilmKey
    ) {
        List<CsvWatchlistEntry> entries = new ArrayList<>();
        if (options.importDiaryAndReviews()) {
            for (MergedReviewLog log : mergedLogs) {
                MediaItem resolved = resolvedByFilmKey.get(log.filmKey());
                if (resolved == null) {
                    continue;
                }
                entries.add(toResolvedEntry(
                        resolved,
                        log.title(),
                        log.releaseYear(),
                        ProgressStatus.SEEN,
                        log.scaledRating(),
                        log.watchedDate(),
                        log.reviewText()
                ));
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
                entries.add(toResolvedEntry(
                        resolved,
                        rating.title(),
                        rating.releaseYear(),
                        ProgressStatus.SEEN,
                        rating.scaledRating(),
                        null,
                        null
                ));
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
                entries.add(toResolvedEntry(
                        resolved,
                        watched.title(),
                        watched.releaseYear(),
                        ProgressStatus.SEEN,
                        null,
                        null,
                        null
                ));
            }
        }
        return entries;
    }

    private static CsvWatchlistEntry toResolvedEntry(
            MediaItem item,
            String title,
            Integer year,
            ProgressStatus status,
            com.imdbselector.domain.valueobject.Rating rating,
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

    private WatchlistApplyCounts applyWatchlists(
            UserId actorId,
            LetterboxdArchive archive,
            LetterboxdImportOptions options,
            Map<String, MediaItem> resolvedByFilmKey,
            Instant now
    ) {
        Map<String, Watchlist> existingByLowerName = new LinkedHashMap<>();
        for (Watchlist existing : watchlistRepository.findByOwner(actorId)) {
            if (!existing.isDeleted()) {
                existingByLowerName.putIfAbsent(existing.name().trim().toLowerCase(Locale.ROOT), existing);
            }
        }

        int created = 0;
        int updated = 0;
        int itemsLinked = 0;

        if (options.importWatchlist() && !archive.watchlist().isEmpty()) {
            WatchlistResult res = upsertWatchlist(
                    actorId,
                    options.watchlistName(),
                    archive.watchlist(),
                    List.of(),
                    false,
                    options.overwriteConflicts(),
                    resolvedByFilmKey,
                    existingByLowerName,
                    now
            );
            created += res.created;
            updated += res.updated;
            itemsLinked += res.itemsLinked;
        }

        Set<String> selectedSlugs = options.selectedListSlugs() == null
                ? null
                : new LinkedHashSet<>(options.selectedListSlugs());
        for (LetterboxdListExport list : archive.lists()) {
            if (selectedSlugs != null && !selectedSlugs.contains(list.slug())) {
                continue;
            }
            if (list.items().isEmpty()) {
                continue;
            }
            WatchlistResult res = upsertWatchlist(
                    actorId,
                    list.name(),
                    list.items(),
                    list.tags(),
                    options.importListTags(),
                    options.overwriteConflicts(),
                    resolvedByFilmKey,
                    existingByLowerName,
                    now
            );
            created += res.created;
            updated += res.updated;
            itemsLinked += res.itemsLinked;
        }
        return new WatchlistApplyCounts(created, updated, itemsLinked);
    }

    private WatchlistResult upsertWatchlist(
            UserId actorId,
            String rawName,
            List<LetterboxdFilmEntry> sourceItems,
            List<String> rawTags,
            boolean importTags,
            boolean overwriteConflicts,
            Map<String, MediaItem> resolvedByFilmKey,
            Map<String, Watchlist> existingByLowerName,
            Instant now
    ) {
        List<MediaId> mediaIds = new ArrayList<>();
        Set<MediaId> seenIds = new LinkedHashSet<>();
        for (LetterboxdFilmEntry entry : sourceItems) {
            String key = LetterboxdTitleMatcher.canonicalKey(entry.title(), entry.releaseYear(), entry.letterboxdUri());
            MediaItem resolved = resolvedByFilmKey.get(key);
            if (resolved != null && seenIds.add(resolved.id())) {
                mediaIds.add(resolved.id());
            }
        }
        if (mediaIds.isEmpty()) {
            return new WatchlistResult(0, 0, 0);
        }

        String safeName = clampWatchlistName(rawName);
        String nameKey = safeName.toLowerCase(Locale.ROOT);
        Watchlist existing = existingByLowerName.get(nameKey);

        Watchlist target;
        int created = 0;
        int updated = 0;
        int itemsLinked = 0;

        if (existing == null) {
            target = Watchlist.create(actorId, safeName, mediaIds, now);
            target = watchlistRepository.save(target);
            existingByLowerName.put(nameKey, target);
            created = 1;
            itemsLinked = mediaIds.size();
        } else {
            boolean changed = false;
            if (overwriteConflicts) {
                if (!existing.mediaItemIds().equals(mediaIds)) {
                    existing.replaceItems(mediaIds, now);
                    changed = true;
                    itemsLinked = mediaIds.size();
                }
            } else {
                for (MediaId mediaId : mediaIds) {
                    if (existing.addItem(mediaId, now)) {
                        changed = true;
                        itemsLinked++;
                    }
                }
            }
            if (changed) {
                watchlistRepository.save(existing);
                updated = 1;
            }
            target = existing;
        }

        if (importTags && tagRepository != null && rawTags != null && !rawTags.isEmpty()) {
            List<TagSlug> slugs = normalizeTags(rawTags);
            if (!slugs.isEmpty()) {
                for (int i = 0; i < slugs.size(); i++) {
                    TagSlug slug = slugs.get(i);
                    String label = i < rawTags.size() && rawTags.get(i) != null && !rawTags.get(i).isBlank()
                            ? rawTags.get(i).trim()
                            : slug.value();
                    tagRepository.ensureTagExists(slug, label.length() > 64 ? label.substring(0, 64) : label);
                }
                tagRepository.replaceTags(target.id(), slugs);
            }
        }
        return new WatchlistResult(created, updated, itemsLinked);
    }

    private static List<TagSlug> normalizeTags(Collection<String> rawTags) {
        List<TagSlug> slugs = new ArrayList<>();
        Set<TagSlug> seen = new LinkedHashSet<>();
        for (String raw : rawTags) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String sanitized = raw.trim().toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9-]+", "-")
                    .replaceAll("^-+|-+$", "");
            if (sanitized.isEmpty()) {
                continue;
            }
            if (sanitized.length() > TagSlug.MAX_LENGTH) {
                sanitized = sanitized.substring(0, TagSlug.MAX_LENGTH);
            }
            try {
                TagSlug slug = TagSlug.of(sanitized);
                if (seen.add(slug)) {
                    slugs.add(slug);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return slugs;
    }

    private static String clampWatchlistName(String raw) {
        String trimmed = raw == null || raw.isBlank() ? LetterboxdImportOptions.DEFAULT_WATCHLIST_NAME : raw.trim();
        trimmed = trimmed.replaceAll("\\p{Cntrl}", " ").trim();
        if (trimmed.isEmpty()) {
            trimmed = LetterboxdImportOptions.DEFAULT_WATCHLIST_NAME;
        }
        if (trimmed.length() > WatchlistName.MAX_LENGTH) {
            trimmed = trimmed.substring(0, WatchlistName.MAX_LENGTH).trim();
        }
        return WatchlistName.of(trimmed).value();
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

    private record ResolutionBatchStats(
            int newlyCataloged,
            int resolvedViaBoxdIt,
            List<UnresolvedTitle> unresolvedTitles
    ) {
    }

    private record ExternalResolveOutcome(
            CanonicalFilm film,
            MediaItem item,
            CatalogEnrichment enrichment,
            boolean alreadyInCatalog,
            boolean viaBoxdIt,
            String failureReason
    ) {
        private static ExternalResolveOutcome existing(CanonicalFilm film, MediaItem item, boolean viaBoxdIt) {
            return new ExternalResolveOutcome(film, item, null, true, viaBoxdIt, null);
        }

        private static ExternalResolveOutcome cataloged(
                CanonicalFilm film,
                MediaItem item,
                CatalogEnrichment enrichment,
                boolean viaBoxdIt
        ) {
            return new ExternalResolveOutcome(film, item, enrichment, false, viaBoxdIt, null);
        }

        private static ExternalResolveOutcome failed(CanonicalFilm film, String reason) {
            return new ExternalResolveOutcome(film, null, null, false, false, reason);
        }
    }

    private record TxImportCounts(PersonalDataSummary personalSummary, WatchlistApplyCounts watchlistCounts) {
    }

    private record WatchlistApplyCounts(int created, int updated, int itemsLinked) {
    }

    private record WatchlistResult(int created, int updated, int itemsLinked) {
    }

    private static final class RatePacer {
        private final long intervalNanos;
        private long nextAllowedNanos;

        private RatePacer(int requestsPerSecond) {
            this.intervalNanos = 1_000_000_000L / Math.max(1, requestsPerSecond);
            this.nextAllowedNanos = System.nanoTime();
        }

        private void acquire() {
            long waitNanos;
            synchronized (this) {
                long now = System.nanoTime();
                if (now >= nextAllowedNanos) {
                    nextAllowedNanos = now + intervalNanos;
                    waitNanos = 0L;
                } else {
                    waitNanos = nextAllowedNanos - now;
                    nextAllowedNanos += intervalNanos;
                }
            }
            sleepNanos(waitNanos);
        }

        private void pauseSeconds(int seconds) {
            long delayNanos = Math.max(1L, seconds) * 1_000_000_000L;
            synchronized (this) {
                long target = System.nanoTime() + delayNanos;
                if (target > nextAllowedNanos) {
                    nextAllowedNanos = target;
                }
            }
            sleepNanos(delayNanos);
        }

        private static void sleepNanos(long nanos) {
            if (nanos <= 0L) {
                return;
            }
            long millis = nanos / 1_000_000L;
            int extraNanos = (int) (nanos % 1_000_000L);
            try {
                Thread.sleep(millis, extraNanos);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
