package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.CatalogRatingEnrichmentPort.RatingEnrichment;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.CollectionDetails;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogAdaptersTest {
    private HttpServer server;
    private String baseUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void tmdb_find_and_movie_details_maps_tv_movie_and_metadata() {
        respond(server, "/3/find/tt0133093", 200, """
                {"movie_results":[{"id":603}],"tv_results":[]}
                """);
        respond(server, "/3/movie/603", 200, """
                {
                  "id": 603,
                  "title": "The Matrix",
                  "original_title": "The Matrix",
                  "release_date": "1999-03-31",
                  "runtime": 136,
                  "vote_average": 8.2,
                  "vote_count": 25000,
                  "poster_path": "/matrix.jpg",
                  "original_language": "en",
                  "origin_country": ["US"],
                  "overview": "A computer hacker learns about reality.",
                  "genres": [{"id": 28, "name": "Action"}, {"id": 878, "name": "Science Fiction"}],
                  "external_ids": {"imdb_id": "tt0133093"},
                  "credits": {"crew": [{"job": "Director", "name": "Lana Wachowski"}]}
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        LookupOutcome outcome = client.lookupByImdbId(new ImdbId("tt0133093"));

        LookupOutcome.Found found = assertInstanceOf(LookupOutcome.Found.class, outcome);
        MediaItem item = found.item();
        assertEquals(603L, item.tmdbId());
        assertEquals(new ImdbId("tt0133093"), item.imdbId());
        assertEquals("The Matrix", item.title());
        assertEquals("Lana Wachowski", item.director());
        assertEquals(MediaType.MOVIE, item.mediaType());
        assertEquals(Rating.of("8.2"), item.tmdbRating());
        assertEquals(25000, item.tmdbVotes());
        assertEquals("/matrix.jpg", item.posterPath());
        assertEquals("en", item.originalLanguage());
        assertEquals("US", item.originCountry());
        assertTrue(item.genres().contains(Genre.ACTION));
        assertTrue(item.genres().contains(Genre.SCI_FI));
    }

    @Test
    void tmdb_rejects_tv_episodes_as_unsupported_media_type() {
        respond(server, "/3/find/tt0999999", 200, """
                {"movie_results":[],"tv_results":[],"tv_episode_results":[{"id":1}]}
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        LookupOutcome outcome = client.lookupByImdbId(new ImdbId("tt0999999"));
        assertInstanceOf(LookupOutcome.UnsupportedMediaType.class, outcome);
    }

    @Test
    void tmdb_find_prefers_higher_vote_count_tv_over_low_vote_movie_when_unhinted() {
        respond(server, "/3/find/tt0098936", 200, """
                {
                  "movie_results": [{"id": 1851103, "vote_count": 1, "popularity": 0.5}],
                  "tv_results": [{"id": 1920, "vote_count": 2100, "popularity": 45.0}]
                }
                """);
        respond(server, "/3/tv/1920", 200, """
                {
                  "id": 1920,
                  "name": "Twin Peaks",
                  "original_name": "Twin Peaks",
                  "first_air_date": "1990-04-08",
                  "episode_run_time": [47],
                  "vote_average": 8.3,
                  "vote_count": 2100,
                  "genres": [{"id": 18, "name": "Drama"}, {"id": 9648, "name": "Mystery"}],
                  "external_ids": {"imdb_id": "tt0098936"},
                  "created_by": [{"name": "David Lynch"}]
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        LookupOutcome outcome = client.lookupByImdbId(new ImdbId("tt0098936"));

        LookupOutcome.Found found = assertInstanceOf(LookupOutcome.Found.class, outcome);
        assertEquals(1920L, found.item().tmdbId());
        assertEquals(MediaType.TV_SERIES, found.item().mediaType());
    }

    @Test
    void tmdb_find_respects_preferred_media_type_when_both_movie_and_tv_exist() {
        respond(server, "/3/find/tt0098936", 200, """
                {
                  "movie_results": [{"id": 1851103, "vote_count": 1, "popularity": 0.5}],
                  "tv_results": [{"id": 1920, "vote_count": 2100, "popularity": 45.0}]
                }
                """);
        respond(server, "/3/movie/1851103", 200, """
                {
                  "id": 1851103,
                  "title": "Twin Peaks Cut",
                  "release_date": "1990-01-01",
                  "runtime": 90,
                  "vote_average": 8.0,
                  "vote_count": 1,
                  "genres": [{"id": 18, "name": "Drama"}],
                  "external_ids": {"imdb_id": "tt0098936"}
                }
                """);
        respond(server, "/3/tv/1920", 200, """
                {
                  "id": 1920,
                  "name": "Twin Peaks",
                  "first_air_date": "1990-04-08",
                  "episode_run_time": [47],
                  "vote_average": 8.3,
                  "vote_count": 2100,
                  "genres": [{"id": 18, "name": "Drama"}],
                  "external_ids": {"imdb_id": "tt0098936"}
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        LookupOutcome tvOutcome = client.lookupByImdbId(new ImdbId("tt0098936"), MediaType.TV_SERIES);
        LookupOutcome movieOutcome = client.lookupByImdbId(new ImdbId("tt0098936"), MediaType.MOVIE);

        LookupOutcome.Found tvFound = assertInstanceOf(LookupOutcome.Found.class, tvOutcome);
        assertEquals(1920L, tvFound.item().tmdbId());
        assertEquals(MediaType.TV_SERIES, tvFound.item().mediaType());

        LookupOutcome.Found movieFound = assertInstanceOf(LookupOutcome.Found.class, movieOutcome);
        assertEquals(1851103L, movieFound.item().tmdbId());
        assertEquals(MediaType.MOVIE, movieFound.item().mediaType());
    }

    @Test
    void tmdb_discover_respects_min_votes_and_maps_miniseries() {
        respond(server, "/3/tv/popular", 200, """
                {
                  "results": [
                    {"id": 100, "vote_count": 2},
                    {"id": 200, "vote_count": 500}
                  ]
                }
                """);
        respond(server, "/3/tv/200", 200, """
                {
                  "id": 200,
                  "name": "Chernobyl",
                  "original_name": "Chernobyl",
                  "first_air_date": "2019-05-06",
                  "episode_run_time": [],
                  "last_episode_to_air": {"runtime": 65},
                  "type": "Miniseries",
                  "vote_average": 8.7,
                  "vote_count": 500,
                  "genres": [{"id": 18, "name": "Drama"}, {"id": 10764, "name": "Reality"}, {"id": 10767, "name": "Talk"}, {"id": 10762, "name": "Kids"}],
                  "external_ids": {"imdb_id": "tt7366338"},
                  "created_by": [{"name": "Craig Mazin"}]
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        List<MediaItem> discovered = client.discoverPage("tv/popular", 1, 5);
        assertEquals(1, discovered.size());
        assertEquals(MediaType.TV_MINI_SERIES, discovered.get(0).mediaType());
        assertEquals("Chernobyl", discovered.get(0).title());
        assertEquals(65, discovered.get(0).runtimeMinutes());
        assertTrue(discovered.get(0).genres().contains(Genre.REALITY_TV));
        assertTrue(discovered.get(0).genres().contains(Genre.TALK_SHOW));
        assertTrue(discovered.get(0).genres().contains(Genre.FAMILY));
    }

    @Test
    void tmdb_skips_adult_items_in_lookup_and_discovery() {
        respond(server, "/3/find/tt9990001", 200, """
                {"movie_results":[{"id":9001}],"tv_results":[]}
                """);
        respond(server, "/3/movie/9001", 200, """
                {
                  "id": 9001,
                  "title": "Adult Title",
                  "adult": true,
                  "release_date": "2020-01-01"
                }
                """);
        respond(server, "/3/movie/popular", 200, """
                {
                  "results": [
                    {"id": 9001, "vote_count": 50, "adult": true}
                  ]
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        LookupOutcome outcome = client.lookupByImdbId(new ImdbId("tt9990001"));
        assertInstanceOf(LookupOutcome.UnsupportedMediaType.class, outcome);
        assertEquals(0, client.discoverPage("movie/popular", 1, 0).size());
    }

    @Test
    void omdb_enrichment_parses_scores_and_enforces_daily_budget() {
        AtomicInteger calls = new AtomicInteger(0);
        server.createContext("/omdb", exchange -> {
            calls.incrementAndGet();
            String body = """
                    {
                      "Response": "True",
                      "Title": "Short Film",
                      "Type": "movie",
                      "Rated": "PG-13",
                      "Genre": "Short, Drama",
                      "imdbRating": "8.1",
                      "imdbVotes": "1,234",
                      "Metascore": "78",
                      "Ratings": [{"Source": "Rotten Tomatoes", "Value": "92%"}]
                    }
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        Clock clock = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
        OmdbCatalogClient omdb = new OmdbCatalogClient(
                httpClient, objectMapper, clock, baseUrl + "/omdb", "secret-key", true, 1);

        MediaItem existing = MediaItem.builder(MediaId.random(), "Short Film", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1234567"))
                .tmdbId(42L)
                .director("Director")
                .releaseYear(new ReleaseYear(2020))
                .tmdbRating(Rating.of("7.5"))
                .tmdbVotes(100)
                .runtimeMinutes(15)
                .posterPath("/poster.jpg")
                .originalLanguage("ca")
                .overview("Overview")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .build();

        Optional<RatingEnrichment> first = omdb.enrichRatings(existing);
        assertTrue(first.isPresent());
        MediaItem enriched = first.get().item();
        assertEquals(Rating.of("8.1"), enriched.imdbRating());
        assertEquals(1234, enriched.imdbVotes());
        assertEquals(92, enriched.rtCriticScore());
        assertEquals(78, enriched.metacriticScore());
        assertEquals("PG-13", enriched.rated());
        assertEquals(MediaType.SHORT, enriched.mediaType());
        assertEquals(MetadataSource.COMPOSITE, enriched.source());
        assertNotNull(enriched.omdbEnrichedAt());

        Optional<RatingEnrichment> second = omdb.enrichRatings(existing);
        assertTrue(second.isEmpty());
        assertEquals(1, calls.get());
    }

    @Test
    void tmdb_fetch_collection_sorts_blank_and_null_release_dates_last() {
        respond(server, "/3/collection/10", 200, """
                {
                  "id": 10,
                  "name": "Star Wars Collection",
                  "poster_path": "/sw.jpg",
                  "parts": [
                    {"id": 999, "title": "Untitled Spin-off", "release_date": ""},
                    {"id": 1891, "title": "The Empire Strikes Back", "release_date": "1980-05-20"},
                    {"id": 998, "title": "Announced Sequel", "release_date": null},
                    {"id": 11, "title": "Star Wars", "release_date": "1977-05-25"}
                  ]
                }
                """);

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");
        Optional<CollectionDetails> result = client.fetchCollection(10L);

        assertTrue(result.isPresent());
        CollectionDetails details = result.get();
        assertEquals(10L, details.collectionId());
        assertEquals("Star Wars Collection", details.name());
        assertEquals(4, details.totalParts());
        assertEquals(List.of(11L, 1891L, 998L, 999L), details.orderedMovieIds());
    }

    @Test
    void tmdb_search_by_text_respects_media_type_flags() {
        AtomicInteger movieCalls = new AtomicInteger();
        AtomicInteger tvCalls = new AtomicInteger();
        server.createContext("/3/search/movie", exchange -> {
            movieCalls.incrementAndGet();
            byte[] bytes = """
                    {"results":[{"id":603,"title":"The Matrix","release_date":"1999-03-30","vote_average":8.2,"popularity":90.0}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/3/search/tv", exchange -> {
            tvCalls.incrementAndGet();
            byte[] bytes = """
                    {"results":[{"id":1396,"name":"Breaking Bad","first_air_date":"2008-01-20","vote_average":8.9,"popularity":120.0}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        TmdbCatalogClient client = new TmdbCatalogClient(httpClient, objectMapper, baseUrl + "/3", "test-token");

        assertEquals(1, client.searchByText("Matrix", SearchScope.MOVIES, 10).size());
        assertEquals(1, movieCalls.get());
        assertEquals(0, tvCalls.get());

        assertEquals(1, client.searchByText("Breaking", SearchScope.SERIES, 10).size());
        assertEquals(1, movieCalls.get());
        assertEquals(1, tvCalls.get());

        assertEquals(2, client.searchByText("All", SearchScope.ALL, 10).size());
        assertEquals(2, movieCalls.get());
        assertEquals(2, tvCalls.get());
    }

    private static void respond(HttpServer server, String pathPrefix, int status, String json) {
        server.createContext(pathPrefix, exchange -> {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
    }
}
