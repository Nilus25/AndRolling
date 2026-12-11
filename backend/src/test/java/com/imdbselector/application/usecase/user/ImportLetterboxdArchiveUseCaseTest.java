package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.application.port.out.LetterboxdLinkResolverPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.out.csv.ZipLetterboxdArchiveParser;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportLetterboxdArchiveUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-10T14:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void importsFullLetterboxdZipWithMergedReviewsLongTextTmdbOnlyAndIdempotentWatchlists() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();

        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);

        MediaItem matrixLocal = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).originalTitle("The Matrix")
                .director("Wachowski").releaseYear(new ReleaseYear(1999))
                .imdbRating(Rating.of("8.7")).imdbVotes(2_000_000)
                .tmdbRating(Rating.of("8.2")).tmdbVotes(25_000).runtimeMinutes(136)
                .originalLanguage("en").originCountry("US").rated("R")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrixLocal));

        MediaItem queensGambit = MediaItem.builder(MediaId.random(), "The Queen's Gambit", MediaType.TV_MINI_SERIES)
                .imdbId(new ImdbId("tt10048342")).tmdbId(87739L).originalTitle("The Queen's Gambit")
                .director("Scott Frank").releaseYear(new ReleaseYear(2020))
                .imdbRating(Rating.of("8.5")).imdbVotes(600_000)
                .tmdbRating(Rating.of("8.5")).tmdbVotes(5_000).runtimeMinutes(60)
                .originalLanguage("en").originCountry("US").rated("TV-MA")
                .genres(Set.of(Genre.DRAMA)).source(MetadataSource.TMDB).build();
        MediaItem philosophersStone = MediaItem.builder(MediaId.random(), "Harry Potter and the Sorcerer's Stone", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0241527")).tmdbId(671L).originalTitle("Harry Potter and the Philosopher's Stone")
                .director("Chris Columbus").releaseYear(new ReleaseYear(2001))
                .imdbRating(Rating.of("7.7")).imdbVotes(850_000)
                .tmdbRating(Rating.of("7.9")).tmdbVotes(27_000).runtimeMinutes(152)
                .originalLanguage("en").originCountry("US").rated("PG")
                .genres(Set.of(Genre.FANTASY)).source(MetadataSource.TMDB).build();

        AtomicInteger omdbCalls = new AtomicInteger(0);
        MediaCatalogLookupPort catalogLookup = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                omdbCalls.incrementAndGet();
                return new LookupOutcome.NotFound();
            }

            @Override
            public LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
                if (tmdbId == 87739L) {
                    return new LookupOutcome.Found(queensGambit);
                }
                if (tmdbId == 671L) {
                    return new LookupOutcome.Found(philosophersStone);
                }
                return new LookupOutcome.NotFound();
            }

            @Override
            public SearchOutcome searchByTitleAndYear(
                    String query,
                    Integer releaseYear,
                    SearchScope scope,
                    int limit
            ) {
                if ("The Queen's Gambit".equals(query) && scope.includesSeries()) {
                    return new SearchOutcome.Hits(List.of(new CatalogSearchHit(
                            87739L, MediaType.TV_MINI_SERIES, "The Queen's Gambit",
                            "The Queen's Gambit", 2020, null, BigDecimal.valueOf(8.5), BigDecimal.valueOf(80), null
                    )));
                }
                return new SearchOutcome.Hits(List.of());
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
                omdbCalls.incrementAndGet();
                return Optional.empty();
            }
        };

        LetterboxdLinkResolverPort linkResolver = uri -> {
            if ("https://boxd.it/hp1".equals(uri)) {
                return new LetterboxdLinkResolverPort.ResolveOutcome.Resolved(671L, MediaType.MOVIE, new ImdbId("tt0241527"));
            }
            return new LetterboxdLinkResolverPort.ResolveOutcome.NotFound();
        };

        String longReview = "A".repeat(2_500);
        String tooLongReview = "B".repeat(10_400);
        byte[] zipBytes = buildSampleZip(longReview, tooLongReview);

        try (LetterboxdImportJobRegistry registry = new LetterboxdImportJobRegistry(FIXED_CLOCK)) {
            ImportLetterboxdArchiveUseCase useCase = new ImportLetterboxdArchiveUseCase(
                    userRepo,
                    mediaRepo,
                    null,
                    reviewRepo,
                    watchlistRepo,
                    tagRepo,
                    new ZipLetterboxdArchiveParser(),
                    catalogLookup,
                    linkResolver,
                    new NoopTransactionPort(),
                    registry,
                    FIXED_CLOCK,
                    3000,
                    300,
                    200,
                    200
            );

            LetterboxdImportPreview preview = useCase.preview(alice.id(), new ByteArrayInputStream(zipBytes), LetterboxdImportOptions.defaults());
            assertThat(preview.watchedCount()).isEqualTo(2);
            assertThat(preview.matchedInCatalog()).isEqualTo(1);
            assertThat(preview.needsExternalLookup()).isEqualTo(2);
            assertThat(preview.detectedLists()).hasSize(1);
            assertThat(preview.detectedLists().getFirst().name()).isEqualTo("Favorites");

            LetterboxdImportOptions importOptions = new LetterboxdImportOptions(
                    true, true, true, true, "Letterboxd Watchlist", List.of("favorites"), false, false, false);
            LetterboxdImportJobStatus started = useCase.startImport(alice.id(), zipBytes, importOptions);
            LetterboxdImportJobStatus completed = awaitCompletion(useCase, alice.id(), started.jobId());

            assertThat(completed.phase()).isEqualTo(LetterboxdImportJobStatus.Phase.COMPLETED);
            assertThat(omdbCalls.get()).isZero();
            assertThat(useCase.getJobStatus(bob.id(), started.jobId())).isEmpty();

            LetterboxdImportReport report = completed.report();
            assertThat(report).isNotNull();
            assertThat(report.matchedInCatalog()).isEqualTo(1);
            assertThat(report.newlyCataloged()).isEqualTo(2);
            assertThat(report.resolvedViaBoxdIt()).isEqualTo(1);
            assertThat(report.seenAdded()).isEqualTo(2);
            assertThat(report.ratingsAdded()).isEqualTo(2);
            assertThat(report.reviewsAdded()).isEqualTo(2);
            assertThat(report.reviewsTruncated()).isEqualTo(1);
            assertThat(report.watchlistsCreated()).isEqualTo(2);

            User refreshed = userRepo.findById(alice.id()).orElseThrow();
            assertThat(refreshed.seenMediaIds()).contains(matrixLocal.id(), philosophersStone.id());
            assertThat(reviewRepo.findUserRating(alice.id(), matrixLocal.id()).orElseThrow().rating())
                    .isEqualTo(Rating.of("9.0"));

            List<Review> matrixReviews = reviewRepo.findReviewsByUserAndMedia(alice.id(), matrixLocal.id());
            assertThat(matrixReviews).hasSize(1);
            assertThat(matrixReviews.getFirst().reviewText().value()).hasSize(2_500);

            List<Review> hpReviews = reviewRepo.findReviewsByUserAndMedia(alice.id(), philosophersStone.id());
            assertThat(hpReviews).hasSize(1);
            assertThat(hpReviews.getFirst().reviewText().value()).hasSize(ReviewText.MAX_LENGTH);

            List<Watchlist> watchlists = watchlistRepo.findByOwner(alice.id());
            assertThat(watchlists).extracting(Watchlist::name)
                    .containsExactlyInAnyOrder("Letterboxd Watchlist", "Favorites");

            LetterboxdImportJobStatus reimport = useCase.startImport(alice.id(), zipBytes, importOptions);
            LetterboxdImportJobStatus reimportDone = awaitCompletion(useCase, alice.id(), reimport.jobId());
            assertThat(reimportDone.report().watchlistsCreated()).isZero();
            assertThat(reimportDone.report().watchlistsUpdated()).isZero();
            assertThat(watchlistRepo.findByOwner(alice.id())).hasSize(2);
        }
    }

    @Test
    void triggersCircuitBreakerWhenBoxdItRateLimits() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        User alice = User.register("alice", "hash", T0);
        userRepo.save(alice);

        AtomicInteger resolverCalls = new AtomicInteger(0);
        LetterboxdLinkResolverPort failingResolver = uri -> {
            resolverCalls.incrementAndGet();
            return new LetterboxdLinkResolverPort.ResolveOutcome.RateLimited(429);
        };

        byte[] zipBytes = buildManyMissingZip(6);
        try (LetterboxdImportJobRegistry registry = new LetterboxdImportJobRegistry(FIXED_CLOCK)) {
            ImportLetterboxdArchiveUseCase useCase = new ImportLetterboxdArchiveUseCase(
                    userRepo,
                    mediaRepo,
                    null,
                    reviewRepo,
                    watchlistRepo,
                    null,
                    new ZipLetterboxdArchiveParser(),
                    null,
                    failingResolver,
                    new NoopTransactionPort(),
                    registry,
                    FIXED_CLOCK
            );

            assertThat(useCase.getActiveJob(alice.id())).isEmpty();
            LetterboxdImportJobStatus started = useCase.startImport(alice.id(), zipBytes, LetterboxdImportOptions.defaults());
            LetterboxdImportJobStatus done = awaitCompletion(useCase, alice.id(), started.jobId());
            assertThat(done.phase()).isEqualTo(LetterboxdImportJobStatus.Phase.COMPLETED);
            assertThat(done.report().unresolvedTitles()).hasSize(6);
            assertThat(resolverCalls.get()).isLessThanOrEqualTo(5);
        }
    }

    @Test
    void rejectsConcurrentImportForSameUser() {
        User alice = User.register("alice", "hash", T0);
        try (LetterboxdImportJobRegistry registry = new LetterboxdImportJobRegistry(FIXED_CLOCK)) {
            registry.enqueue(alice.id(), 10, handle -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            assertThatThrownBy(() -> registry.enqueue(alice.id(), 5, handle -> {}))
                    .isInstanceOf(DuplicateResourceException.class);
        }
    }

    @Test
    void resolvesCanonicalPersistedMediaIdsOnCollisionBeforeSavingEnrichmentAndUserState() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();

        User alice = User.register("alice", "hash", T0);
        userRepo.save(alice);

        MediaItem canonicalExisting = MediaItem.builder(MediaId.random(), "Canonical DB Title", MediaType.MOVIE)
                .imdbId(new ImdbId("tt9990001")).originalTitle("Canonical DB Title")
                .director("Director One").releaseYear(new ReleaseYear(2010))
                .imdbRating(Rating.of("7.5")).imdbVotes(10_000)
                .tmdbRating(Rating.of("7.5")).tmdbVotes(1_000).runtimeMinutes(110)
                .originalLanguage("en").originCountry("US").rated("PG-13")
                .genres(Set.of(Genre.DRAMA)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(canonicalExisting));

        List<MediaId> persistedEnrichmentTargets = Collections.synchronizedList(new ArrayList<>());
        CatalogEnrichmentRepositoryPort enrichmentRepo = new CatalogEnrichmentRepositoryPort() {
            @Override
            public void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment) {
                if (mediaRepo.findById(mediaId).isEmpty()) {
                    throw new IllegalStateException("FK violation: missing media_items row for " + mediaId);
                }
                persistedEnrichmentTargets.add(mediaId);
            }

            @Override
            public void saveOmdbAwards(MediaId mediaId, String awardsText) {
            }

            @Override
            public Optional<Franchise> findFranchise(long tmdbCollectionId) {
                return Optional.empty();
            }

            @Override
            public void saveFranchise(Franchise franchise) {
            }
        };

        MediaId phantomExistingDuplicateId = MediaId.random();
        MediaCatalogLookupPort catalogLookup = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                return new LookupOutcome.NotFound();
            }

            @Override
            public LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
                if (tmdbId == 9990001L) {
                    MediaItem phantomDuplicate = MediaItem.builder(phantomExistingDuplicateId, "Letterboxd Alias One", MediaType.MOVIE)
                            .imdbId(new ImdbId("tt9990001")).tmdbId(9990001L).originalTitle("Letterboxd Alias One")
                            .director("Director One").releaseYear(new ReleaseYear(2010))
                            .imdbRating(Rating.of("7.5")).imdbVotes(10_000)
                            .tmdbRating(Rating.of("7.5")).tmdbVotes(1_000).runtimeMinutes(110)
                            .originalLanguage("en").originCountry("US").rated("PG-13")
                            .genres(Set.of(Genre.DRAMA)).source(MetadataSource.TMDB).build();
                    return new LookupOutcome.Found(phantomDuplicate, CatalogEnrichment.empty().withAwardsText("Award One"));
                }
                if (tmdbId == 8880001L) {
                    MediaItem freshCopy = MediaItem.builder(MediaId.random(), "In-Batch Collision Film", MediaType.MOVIE)
                            .tmdbId(8880001L).originalTitle("In-Batch Collision Film")
                            .director("Director Two").releaseYear(new ReleaseYear(2018))
                            .imdbRating(Rating.of("8.0")).imdbVotes(5_000)
                            .tmdbRating(Rating.of("8.0")).tmdbVotes(500).runtimeMinutes(95)
                            .originalLanguage("en").originCountry("US").rated("R")
                            .genres(Set.of(Genre.THRILLER)).source(MetadataSource.TMDB).build();
                    return new LookupOutcome.Found(freshCopy, CatalogEnrichment.empty().withAwardsText("Award Two"));
                }
                return new LookupOutcome.NotFound();
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
                return Optional.empty();
            }
        };

        LetterboxdLinkResolverPort linkResolver = uri -> switch (uri) {
            case "https://boxd.it/dup1" -> new LetterboxdLinkResolverPort.ResolveOutcome.Resolved(9990001L, MediaType.MOVIE, null);
            case "https://boxd.it/inb1", "https://boxd.it/inb2" ->
                    new LetterboxdLinkResolverPort.ResolveOutcome.Resolved(8880001L, MediaType.MOVIE, null);
            default -> new LetterboxdLinkResolverPort.ResolveOutcome.NotFound();
        };

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "watched.csv", """
                    Date,Name,Year,Letterboxd URI
                    2021-01-10,Letterboxd Alias One,2010,https://boxd.it/dup1
                    2021-02-15,In-Batch Collision Film,2018,https://boxd.it/inb1
                    2021-03-20,In-Batch Collision Film Alt,2018,https://boxd.it/inb2
                    """);
            writeEntry(zos, "watchlist.csv", """
                    Date,Name,Year,Letterboxd URI
                    2021-04-01,Letterboxd Alias One,2010,https://boxd.it/dup1
                    """);
        }

        try (LetterboxdImportJobRegistry registry = new LetterboxdImportJobRegistry(FIXED_CLOCK)) {
            ImportLetterboxdArchiveUseCase useCase = new ImportLetterboxdArchiveUseCase(
                    userRepo,
                    mediaRepo,
                    enrichmentRepo,
                    reviewRepo,
                    watchlistRepo,
                    tagRepo,
                    new ZipLetterboxdArchiveParser(),
                    catalogLookup,
                    linkResolver,
                    new NoopTransactionPort(),
                    registry,
                    FIXED_CLOCK,
                    3000,
                    300,
                    200,
                    200
            );

            LetterboxdImportJobStatus started = useCase.startImport(
                    alice.id(), baos.toByteArray(), LetterboxdImportOptions.defaults()
            );
            LetterboxdImportJobStatus done = awaitCompletion(useCase, alice.id(), started.jobId());

            assertThat(done.phase()).isEqualTo(LetterboxdImportJobStatus.Phase.COMPLETED);
            MediaItem persistedTmdb888 = mediaRepo.findByTmdbId(8880001L).orElseThrow();
            assertThat(persistedEnrichmentTargets)
                    .containsExactlyInAnyOrder(canonicalExisting.id(), persistedTmdb888.id())
                    .doesNotContain(phantomExistingDuplicateId);

            User refreshed = userRepo.findById(alice.id()).orElseThrow();
            assertThat(refreshed.seenMediaIds())
                    .containsExactlyInAnyOrder(canonicalExisting.id(), persistedTmdb888.id());

            List<Watchlist> watchlists = watchlistRepo.findByOwner(alice.id());
            assertThat(watchlists).hasSize(1);
            assertThat(watchlists.getFirst().mediaItemIds()).containsExactly(canonicalExisting.id());
        }
    }

    @Test
    void sanitizesUnexpectedTechnicalErrorsWhilePreservingDomainErrorsInAsyncJobs() throws Exception {
        User alice = User.register("alice", "hash", T0);
        AtomicReference<java.util.UUID> observedJobId = new AtomicReference<>();
        AtomicReference<Throwable> observedError = new AtomicReference<>();
        try (LetterboxdImportJobRegistry registry = new LetterboxdImportJobRegistry(
                FIXED_CLOCK,
                (jobId, error) -> {
                    observedJobId.set(jobId);
                    observedError.set(error);
                }
        )) {
            LetterboxdImportJobStatus techStarted = registry.enqueue(alice.id(), 1, handle -> {
                throw new IllegalStateException("SQL [insert into \"media_credits\" ...]");
            });
            LetterboxdImportJobStatus techFailed = awaitRegistryTerminal(registry, alice.id(), techStarted.jobId());
            assertThat(techFailed.phase()).isEqualTo(LetterboxdImportJobStatus.Phase.FAILED);
            assertThat(techFailed.error())
                    .contains("unexpected server error")
                    .contains(techStarted.jobId().toString())
                    .doesNotContain("SQL")
                    .doesNotContain("media_credits");
            assertThat(observedJobId.get()).isEqualTo(techStarted.jobId());
            assertThat(observedError.get()).isInstanceOf(IllegalStateException.class);

            observedJobId.set(null);
            observedError.set(null);

            LetterboxdImportJobStatus domainStarted = registry.enqueue(alice.id(), 1, handle -> {
                throw new InvalidCsvException("Archive does not look like a Letterboxd export");
            });
            LetterboxdImportJobStatus domainFailed = awaitRegistryTerminal(registry, alice.id(), domainStarted.jobId());
            assertThat(domainFailed.phase()).isEqualTo(LetterboxdImportJobStatus.Phase.FAILED);
            assertThat(domainFailed.error()).isEqualTo("Archive does not look like a Letterboxd export");
            assertThat(observedJobId.get()).isNull();
            assertThat(observedError.get()).isNull();
        }
    }

    private static LetterboxdImportJobStatus awaitRegistryTerminal(
            LetterboxdImportJobRegistry registry,
            UserId userId,
            java.util.UUID jobId
    ) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            Optional<LetterboxdImportJobStatus> status = registry.findJob(userId, jobId);
            if (status.isPresent() && status.get().phase().isTerminal()) {
                return status.get();
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for job terminal state");
    }

    private static LetterboxdImportJobStatus awaitCompletion(
            ImportLetterboxdArchiveUseCase useCase,
            UserId userId,
            java.util.UUID jobId
    ) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            Optional<LetterboxdImportJobStatus> status = useCase.getJobStatus(userId, jobId);
            if (status.isPresent() && status.get().phase().isTerminal()) {
                return status.get();
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for Letterboxd import job completion");
    }

    private static byte[] buildSampleZip(String longReview, String tooLongReview) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "watched.csv", """
                    Date,Name,Year,Letterboxd URI
                    2020-04-12,The Matrix,1999,https://boxd.it/mtx
                    2020-05-01,Harry Potter and the Philosopher's Stone,2001,https://boxd.it/hp1
                    """);
            writeEntry(zos, "ratings.csv", """
                    Date,Name,Year,Letterboxd URI,Rating
                    2022-02-02,The Matrix,1999,https://boxd.it/mtx,4.5
                    2022-02-03,Harry Potter and the Philosopher's Stone,2001,https://boxd.it/hp1,4.0
                    """);
            writeEntry(zos, "diary.csv", """
                    Date,Name,Year,Letterboxd URI,Rating,Rewatch,Tags,Watched Date
                    2021-04-12,The Matrix,1999,https://boxd.it/log1,4.5,,,2021-04-10
                    """);
            writeEntry(zos, "reviews.csv", "Date,Name,Year,Letterboxd URI,Rating,Rewatch,Review,Tags,Watched Date\n"
                    + "2021-04-12,The Matrix,1999,https://boxd.it/log1,4.5,,\"" + longReview + "\",,2021-04-10\n"
                    + "2021-04-13,Harry Potter and the Philosopher's Stone,2001,https://boxd.it/log2,4.0,,\"" + tooLongReview + "\",,2021-04-11\n");
            writeEntry(zos, "watchlist.csv", """
                    Date,Name,Year,Letterboxd URI
                    2021-01-01,The Queen's Gambit,2020,https://boxd.it/qg
                    """);
            writeEntry(zos, "lists/favorites.csv", """
                    Letterboxd list export v7
                    Date,Name,Tags,URL,Description
                    2022-01-01,Favorites,,https://boxd.it/list1,

                    Position,Name,Year,URL,Description
                    1,The Matrix,1999,https://boxd.it/mtx,
                    2,Harry Potter and the Philosopher's Stone,2001,https://boxd.it/hp1,
                    """);
        }
        return baos.toByteArray();
    }

    private static byte[] buildManyMissingZip(int count) throws IOException {
        StringBuilder sb = new StringBuilder("Date,Name,Year,Letterboxd URI\n");
        for (int i = 1; i <= count; i++) {
            sb.append("2022-01-01,Missing Film ").append(i).append(",2020,https://boxd.it/m").append(i).append("\n");
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "watched.csv", sb.toString());
        }
        return baos.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
