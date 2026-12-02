package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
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

        MediaItem existing = new MediaItem(
                MediaId.random(),
                new ImdbId("tt1234567"),
                42L,
                "Short Film",
                null,
                "Director",
                new ReleaseYear(2020),
                null,
                null,
                Rating.of("7.5"),
                100,
                null,
                null,
                15,
                MediaType.MOVIE,
                "/poster.jpg",
                "ca",
                "Overview",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );

        Optional<MediaItem> first = omdb.enrichFromOmdb(existing);
        assertTrue(first.isPresent());
        MediaItem enriched = first.get();
        assertEquals(Rating.of("8.1"), enriched.imdbRating());
        assertEquals(1234, enriched.imdbVotes());
        assertEquals(92, enriched.rtCriticScore());
        assertEquals(78, enriched.metacriticScore());
        assertEquals("PG-13", enriched.rated());
        assertEquals(MediaType.SHORT, enriched.mediaType());
        assertEquals(MetadataSource.COMPOSITE, enriched.source());
        assertNotNull(enriched.omdbEnrichedAt());

        Optional<MediaItem> second = omdb.enrichFromOmdb(existing);
        assertTrue(second.isEmpty());
        assertEquals(1, calls.get());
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
