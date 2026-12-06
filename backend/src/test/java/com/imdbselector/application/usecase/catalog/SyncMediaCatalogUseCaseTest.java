package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.domain.model.MediaItem;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SyncMediaCatalogUseCaseTest {
    @Test
    void sync_backfills_discovers_and_enriches_within_limits() {
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        MediaItem legacyItem = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                Rating.of("9.3"),
                142,
                2_900_000,
                MediaType.MOVIE,
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.CSV
        );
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
                    return new LookupOutcome.Found(new MediaItem(
                            MediaId.random(),
                            imdbId,
                            278L,
                            "The Shawshank Redemption",
                            "The Shawshank Redemption",
                            "Frank Darabont",
                            new ReleaseYear(1994),
                            null,
                            null,
                            Rating.of("8.7"),
                            27000,
                            null,
                            null,
                            142,
                            MediaType.MOVIE,
                            "/shawshank.jpg",
                            "en",
                            "Framed in the 1940s.",
                            null,
                            Set.of(Genre.DRAMA),
                            MetadataSource.TMDB,
                            null
                    ));
                }
                return new LookupOutcome.NotFound();
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                if ("movie/popular".equals(feedName) && page == 1) {
                    return List.of(new MediaItem(
                            MediaId.random(),
                            null,
                            999001L,
                            "Tmdb Only Film",
                            null,
                            "Jane Doe",
                            new ReleaseYear(2024),
                            null,
                            null,
                            Rating.of("7.4"),
                            120,
                            null,
                            null,
                            105,
                            MediaType.MOVIE,
                            "/tmdb-only.jpg",
                            "ca",
                            "Discovered from TMDB.",
                            null,
                            Set.of(Genre.DRAMA),
                            MetadataSource.TMDB,
                            null
                    ));
                }
                return List.of();
            }

            @Override
            public Optional<MediaItem> enrichFromOmdb(MediaItem existing) {
                return Optional.of(new MediaItem(
                        existing.id(),
                        existing.imdbId(),
                        existing.tmdbId(),
                        existing.title(),
                        existing.originalTitle(),
                        existing.director(),
                        existing.releaseYear(),
                        existing.imdbRating(),
                        existing.imdbVotes(),
                        existing.tmdbRating(),
                        existing.tmdbVotes(),
                        91,
                        82,
                        existing.runtimeMinutes(),
                        existing.mediaType(),
                        existing.posterPath(),
                        existing.originalLanguage(),
                        existing.overview(),
                        existing.imdbUrl(),
                        existing.genres(),
                        MetadataSource.COMPOSITE,
                        Instant.parse("2026-06-01T12:00:00Z")
                ));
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
        MediaItem tmdbDiscoveredRow = new MediaItem(
                MediaId.random(),
                null,
                1600L,
                "The Double Life of Véronique",
                null,
                "Krzysztof Kieślowski",
                new ReleaseYear(1991),
                null,
                null,
                Rating.of("7.5"),
                942,
                null,
                null,
                98,
                MediaType.MOVIE,
                "/veronique.jpg",
                "fr",
                "Existing TMDB-only row.",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );
        MediaItem csvRow = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0101765"),
                "The Double Life of Véronique",
                null,
                "Krzysztof Kieślowski",
                new ReleaseYear(1991),
                Rating.of("7.6"),
                98,
                57749,
                MediaType.MOVIE,
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.CSV
        );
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
                return new LookupOutcome.Found(new MediaItem(
                        MediaId.random(),
                        imdbId,
                        1600L,
                        "The Double Life of Véronique",
                        "La Double Vie de Véronique",
                        "Krzysztof Kieślowski",
                        new ReleaseYear(1991),
                        Rating.of("7.6"),
                        57749,
                        Rating.of("7.5"),
                        942,
                        null,
                        86,
                        98,
                        MediaType.MOVIE,
                        "/veronique.jpg",
                        "fr",
                        "PL, FR",
                        "R",
                        "Overview",
                        null,
                        Set.of(Genre.DRAMA),
                        MetadataSource.COMPOSITE,
                        Instant.parse("2026-06-01T12:00:00Z")
                ));
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<MediaItem> enrichFromOmdb(MediaItem existing) {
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

        MediaItem existingSeries = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0101198"),
                3114L,
                "Silk Stalkings",
                "Silk Stalkings",
                null,
                new ReleaseYear(1991),
                Rating.of("6.8"),
                3_000,
                Rating.of("6.5"),
                50,
                null,
                null,
                45,
                MediaType.TV_SERIES,
                "/silk.jpg",
                "en",
                "US",
                "TV-14",
                "Detectives.",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                Instant.parse("2026-06-01T12:00:00Z")
        );
        MediaItem csvMovie = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0049730"),
                null,
                "The Searchers",
                null,
                "John Ford",
                new ReleaseYear(1956),
                Rating.of("7.8"),
                104_000,
                null,
                null,
                null,
                null,
                119,
                MediaType.MOVIE,
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of(Genre.WESTERN),
                MetadataSource.CSV,
                null
        );
        repo.insertMissing(List.of(existingSeries, csvMovie));

        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                return new LookupOutcome.Found(new MediaItem(
                        MediaId.random(),
                        imdbId,
                        3114L,
                        "The Searchers",
                        "The Searchers",
                        "John Ford",
                        new ReleaseYear(1956),
                        null,
                        null,
                        Rating.of("7.7"),
                        1675,
                        null,
                        null,
                        119,
                        MediaType.MOVIE,
                        "/searchers.jpg",
                        "en",
                        "US",
                        "Approved",
                        "Civil War veteran.",
                        null,
                        Set.of(Genre.WESTERN),
                        MetadataSource.COMPOSITE,
                        Instant.parse("2026-06-01T12:00:00Z")
                ));
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<MediaItem> enrichFromOmdb(MediaItem existing) {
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
}
