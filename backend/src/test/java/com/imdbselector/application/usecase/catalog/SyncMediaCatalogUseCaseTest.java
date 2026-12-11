package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SyncMediaCatalogUseCaseTest {
    @Test
    void sync_backfills_discovers_and_enriches_within_limits() {
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        MediaItem legacyItem = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of("9.3"))
                .runtimeMinutes(142)
                .imdbVotes(2_900_000)
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
        repo.insertMissing(List.of(legacyItem));

        Map<String, CatalogSyncStateRepository.SyncState> syncStates = new LinkedHashMap<>();
        CatalogSyncStateRepository syncStateRepo = new CatalogSyncStateRepository() {
            @Override
            public Optional<SyncState> findByFeedName(String feedName) {
                return Optional.ofNullable(syncStates.get(feedName));
            }

            @Override
            public List<SyncState> findAll() {
                return List.copyOf(syncStates.values());
            }

            @Override
            public void save(SyncState state) {
                syncStates.put(state.feedName(), state);
            }
        };

        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                if (imdbId.equals(legacyItem.imdbId())) {
                    return new LookupOutcome.Found(MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                            .imdbId(imdbId)
                            .tmdbId(278L)
                            .originalTitle("The Shawshank Redemption")
                            .director("Frank Darabont")
                            .releaseYear(new ReleaseYear(1994))
                            .tmdbRating(Rating.of("8.7"))
                            .tmdbVotes(27000)
                            .runtimeMinutes(142)
                            .posterPath("/shawshank.jpg")
                            .originalLanguage("en")
                            .overview("Framed in the 1940s.")
                            .genres(Set.of(Genre.DRAMA))
                            .source(MetadataSource.TMDB)
                            .build());
                }
                return new LookupOutcome.NotFound();
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                if ("movie/popular".equals(feedName) && page == 1) {
                    return List.of(MediaItem.builder(MediaId.random(), "Tmdb Only Film", MediaType.MOVIE)
                            .tmdbId(999001L)
                            .director("Jane Doe")
                            .releaseYear(new ReleaseYear(2024))
                            .tmdbRating(Rating.of("7.4"))
                            .tmdbVotes(120)
                            .runtimeMinutes(105)
                            .posterPath("/tmdb-only.jpg")
                            .originalLanguage("ca")
                            .overview("Discovered from TMDB.")
                            .genres(Set.of(Genre.DRAMA))
                            .source(MetadataSource.TMDB)
                            .build());
                }
                return List.of();
            }

            @Override
            public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
                return Optional.of(new RatingEnrichment(MediaItem.builder(existing.id(), existing.title(), existing.mediaType())
                        .imdbId(existing.imdbId())
                        .tmdbId(existing.tmdbId())
                        .originalTitle(existing.originalTitle())
                        .director(existing.director())
                        .releaseYear(existing.releaseYear())
                        .imdbRating(existing.imdbRating())
                        .imdbVotes(existing.imdbVotes())
                        .tmdbRating(existing.tmdbRating())
                        .tmdbVotes(existing.tmdbVotes())
                        .rtCriticScore(91)
                        .metacriticScore(82)
                        .runtimeMinutes(existing.runtimeMinutes())
                        .posterPath(existing.posterPath())
                        .originalLanguage(existing.originalLanguage())
                        .overview(existing.overview())
                        .imdbUrl(existing.imdbUrl())
                        .genres(existing.genres())
                        .source(MetadataSource.COMPOSITE)
                        .omdbEnrichedAt(Instant.parse("2026-06-01T12:00:00Z"))
                        .build(), null));
            }
        };

        Clock clock = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
        SyncMediaCatalogUseCase useCase = new SyncMediaCatalogUseCase(
                repo, lookupPort, syncStateRepo, clock, 50_000, 5);

        SyncMediaCatalogUseCase.SyncReport report = useCase.execute();

        assertEquals(1, report.backfilledCount());
        assertEquals(1, report.discoveredCount());
        assertEquals(1, report.omdbEnrichedCount());
        assertEquals(2L, repo.countAll());
        assertEquals(2, syncStates.get("movie/popular").nextPage());
        MediaItem updated = repo.findById(legacyItem.id()).orElseThrow();
        assertEquals(278L, updated.tmdbId());
        assertEquals(91, updated.rtCriticScore());
        assertTrue(repo.findByTmdbId(999001L).isPresent());
    }

    @Test
    void backfill_skips_claiming_tmdb_id_when_already_owned_by_another_row() {
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        MediaItem tmdbDiscoveredRow = MediaItem.builder(MediaId.random(), "The Double Life of Véronique", MediaType.MOVIE)
                .tmdbId(1600L)
                .director("Krzysztof Kieślowski")
                .releaseYear(new ReleaseYear(1991))
                .tmdbRating(Rating.of("7.5"))
                .tmdbVotes(942)
                .runtimeMinutes(98)
                .posterPath("/veronique.jpg")
                .originalLanguage("fr")
                .overview("Existing TMDB-only row.")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .build();
        MediaItem csvRow = MediaItem.builder(MediaId.random(), "The Double Life of Véronique", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0101765"))
                .director("Krzysztof Kieślowski")
                .releaseYear(new ReleaseYear(1991))
                .imdbRating(Rating.of("7.6"))
                .runtimeMinutes(98)
                .imdbVotes(57749)
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
        repo.insertMissing(List.of(tmdbDiscoveredRow, csvRow));

        CatalogSyncStateRepository syncStateRepo = new CatalogSyncStateRepository() {
            @Override
            public Optional<SyncState> findByFeedName(String feedName) {
                return Optional.empty();
            }

            @Override
            public List<SyncState> findAll() {
                return List.of();
            }

            @Override
            public void save(SyncState state) {
            }
        };

        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                return new LookupOutcome.Found(MediaItem.builder(MediaId.random(), "The Double Life of Véronique", MediaType.MOVIE)
                        .imdbId(imdbId)
                        .tmdbId(1600L)
                        .originalTitle("La Double Vie de Véronique")
                        .director("Krzysztof Kieślowski")
                        .releaseYear(new ReleaseYear(1991))
                        .imdbRating(Rating.of("7.6"))
                        .imdbVotes(57749)
                        .tmdbRating(Rating.of("7.5"))
                        .tmdbVotes(942)
                        .metacriticScore(86)
                        .runtimeMinutes(98)
                        .posterPath("/veronique.jpg")
                        .originalLanguage("fr")
                        .originCountry("PL, FR")
                        .rated("R")
                        .overview("Overview")
                        .genres(Set.of(Genre.DRAMA))
                        .source(MetadataSource.COMPOSITE)
                        .omdbEnrichedAt(Instant.parse("2026-06-01T12:00:00Z"))
                        .build());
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

        Clock clock = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
        SyncMediaCatalogUseCase useCase = new SyncMediaCatalogUseCase(
                repo, lookupPort, syncStateRepo, clock, 50_000, 0);

        SyncMediaCatalogUseCase.SyncReport report = useCase.execute();

        assertEquals(1, report.backfilledCount());
        MediaItem updatedCsvRow = repo.findById(csvRow.id()).orElseThrow();
        assertEquals(null, updatedCsvRow.tmdbId());
        assertEquals(MetadataSource.COMPOSITE, updatedCsvRow.source());
        assertEquals("R", updatedCsvRow.rated());
        assertEquals("PL, FR", updatedCsvRow.originCountry());
    }

    @Test
    void backfillAllowsSameTmdbIdAcrossDifferentMediaTypes() {
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        CatalogSyncStateRepository syncStateRepo = new CatalogSyncStateRepository() {
            @Override
            public Optional<SyncState> findByFeedName(String feedName) {
                return Optional.empty();
            }

            @Override
            public List<SyncState> findAll() {
                return List.of();
            }

            @Override
            public void save(SyncState state) {
            }
        };

        MediaItem existingSeries = MediaItem.builder(MediaId.random(), "Silk Stalkings", MediaType.TV_SERIES)
                .imdbId(new ImdbId("tt0101198")).tmdbId(3114L).originalTitle("Silk Stalkings")
                .releaseYear(new ReleaseYear(1991)).imdbRating(Rating.of("6.8")).imdbVotes(3_000)
                .tmdbRating(Rating.of("6.5")).tmdbVotes(50).runtimeMinutes(45).posterPath("/silk.jpg")
                .originalLanguage("en").originCountry("US").rated("TV-14").overview("Detectives.")
                .genres(Set.of(Genre.DRAMA)).source(MetadataSource.TMDB)
                .omdbEnrichedAt(Instant.parse("2026-06-01T12:00:00Z")).build();
        MediaItem csvMovie = MediaItem.builder(MediaId.random(), "The Searchers", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0049730")).director("John Ford").releaseYear(new ReleaseYear(1956))
                .imdbRating(Rating.of("7.8")).imdbVotes(104_000).runtimeMinutes(119)
                .genres(Set.of(Genre.WESTERN)).source(MetadataSource.CSV).build();
        repo.insertMissing(List.of(existingSeries, csvMovie));

        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                return new LookupOutcome.Found(MediaItem.builder(MediaId.random(), "The Searchers", MediaType.MOVIE)
                        .imdbId(imdbId).tmdbId(3114L).originalTitle("The Searchers").director("John Ford")
                        .releaseYear(new ReleaseYear(1956)).tmdbRating(Rating.of("7.7")).tmdbVotes(1675)
                        .runtimeMinutes(119).posterPath("/searchers.jpg").originalLanguage("en")
                        .originCountry("US").rated("Approved").overview("Civil War veteran.")
                        .genres(Set.of(Genre.WESTERN)).source(MetadataSource.COMPOSITE)
                        .omdbEnrichedAt(Instant.parse("2026-06-01T12:00:00Z")).build());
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

        Clock clock = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
        SyncMediaCatalogUseCase useCase = new SyncMediaCatalogUseCase(
                repo, lookupPort, syncStateRepo, clock, 50_000, 0);

        SyncMediaCatalogUseCase.SyncReport report = useCase.execute();

        assertEquals(1, report.backfilledCount());
        MediaItem updatedMovie = repo.findById(csvMovie.id()).orElseThrow();
        assertEquals(3114L, updatedMovie.tmdbId());
        assertEquals(MediaType.MOVIE, updatedMovie.mediaType());
    }

    @Test
    void backfillResolvesCollectionPositionEvenWhenFranchiseIsAlreadyCached() {
        Instant now = Instant.parse("2026-06-01T12:00:00Z");
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        CatalogSyncStateRepository syncStateRepo = new CatalogSyncStateRepository() {
            @Override
            public Optional<SyncState> findByFeedName(String feedName) {
                return Optional.empty();
            }

            @Override
            public List<SyncState> findAll() {
                return List.of();
            }

            @Override
            public void save(SyncState state) {
            }
        };

        MediaItem partTwo = MediaItem.builder(MediaId.random(), "The Empire Strikes Back", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0080684")).releaseYear(new ReleaseYear(1980))
                .imdbRating(Rating.of("8.7")).imdbVotes(1_400_000).runtimeMinutes(124)
                .originalLanguage("en").originCountry("US").genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.CSV).build();
        MediaItem partThree = MediaItem.builder(MediaId.random(), "Return of the Jedi", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0086190")).releaseYear(new ReleaseYear(1983))
                .imdbRating(Rating.of("8.3")).imdbVotes(1_100_000).runtimeMinutes(131)
                .originalLanguage("en").originCountry("US").genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.CSV).build();
        repo.upsertAuthoritative(List.of(partTwo, partThree));

        Franchise cachedFranchise = new Franchise(
                10L,
                "Star Wars Collection",
                "/sw.jpg",
                3,
                now.minus(1, ChronoUnit.DAYS),
                now.plus(30, ChronoUnit.DAYS)
        );
        Map<MediaId, CatalogEnrichment> savedEnrichments = new HashMap<>();
        CatalogEnrichmentRepositoryPort enrichmentRepo = new CatalogEnrichmentRepositoryPort() {
            @Override
            public void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment) {
                savedEnrichments.put(mediaId, enrichment);
            }

            @Override
            public void saveOmdbAwards(MediaId mediaId, String awardsText) {
            }

            @Override
            public Optional<Franchise> findFranchise(long tmdbCollectionId) {
                return tmdbCollectionId == 10L ? Optional.of(cachedFranchise) : Optional.empty();
            }

            @Override
            public void saveFranchise(Franchise franchise) {
            }
        };

        AtomicInteger collectionFetchCount = new AtomicInteger();
        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                long tmdbId = imdbId.value().equals("tt0080684") ? 1891L : 1892L;
                MediaItem item = MediaItem.builder(
                                MediaId.random(),
                                imdbId.value().equals("tt0080684") ? "The Empire Strikes Back" : "Return of the Jedi",
                                MediaType.MOVIE)
                        .imdbId(imdbId)
                        .tmdbId(tmdbId)
                        .releaseYear(new ReleaseYear(imdbId.value().equals("tt0080684") ? 1980 : 1983))
                        .tmdbRating(Rating.of("8.4"))
                        .tmdbVotes(15_000)
                        .runtimeMinutes(124)
                        .posterPath("/poster.jpg")
                        .originalLanguage("en")
                        .originCountry("US")
                        .overview("Overview")
                        .genres(Set.of(Genre.SCI_FI))
                        .source(MetadataSource.TMDB)
                        .omdbEnrichedAt(now)
                        .build();
                CatalogEnrichment enrichment = new CatalogEnrichment(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        cachedFranchise,
                        new FranchisePlacement(10L, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        now,
                        now.plus(30, ChronoUnit.DAYS)
                );
                return new LookupOutcome.Found(item, enrichment);
            }

            @Override
            public Optional<CollectionDetails> fetchCollection(long tmdbCollectionId) {
                collectionFetchCount.incrementAndGet();
                return Optional.of(new CollectionDetails(
                        10L,
                        "Star Wars Collection",
                        "/sw.jpg",
                        3,
                        List.of(11L, 1891L, 1892L)
                ));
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

        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        SyncMediaCatalogUseCase useCase = new SyncMediaCatalogUseCase(
                repo, lookupPort, syncStateRepo, enrichmentRepo, clock, 50_000, 0);

        SyncMediaCatalogUseCase.TmdbSyncReport report = useCase.executeTmdbPass();

        assertEquals(2, report.backfilledCount());
        assertEquals(1, collectionFetchCount.get());
        assertEquals(2, savedEnrichments.get(partTwo.id()).franchisePlacement().partNumber());
        assertEquals(3, savedEnrichments.get(partThree.id()).franchisePlacement().partNumber());
    }
}
