package com.imdbselector.infrastructure.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.PatchWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistOperationUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson;
import org.junit.jupiter.api.Test;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistOperationsHttpApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void enforcesAuthPreviewApplyAndBatchUndoEndpoints() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        NoopTransactionPort tx = new NoopTransactionPort();
        Clock clock = Clock.fixed(T0, ZoneOffset.UTC);

        MediaItem m1 = media("tt0133093", "The Matrix", 1999);
        MediaItem m2 = media("tt0083658", "Blade Runner", 1982);
        MediaItem m3 = media("tt1160419", "Dune", 2021);
        mediaRepo.upsertAuthoritative(List.of(m1, m2, m3));

        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter jwt = new JwtTokenAdapter("test-secret-0123456789abcdef0123456789abcdef", clock, Duration.ofHours(1));
        AuthRequestContext authContext = new AuthRequestContext(new AuthenticateTokenUseCase(jwt, userRepo), false);

        ObjectMapper javalinMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Javalin app = Javalin.create(cfg -> {
            cfg.http.defaultContentType = "application/json";
            cfg.jsonMapper(new JavalinJackson(javalinMapper, false));
        });
        HttpObservability.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, jwt, tx, clock),
                new LoginUserUseCase(userRepo, hasher, jwt),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, jwt, tx),
                new GetUserDetailsUseCase(userRepo, mediaRepo),
                authContext
        ).registerRoutes(app);
        new WatchlistOperationsController(
                new PreviewWatchlistOperationUseCase(
                        wlRepo, subRepo, virtualPort, null, mediaRepo, userRepo, reviewRepo, null,
                        RegionCode.of("ES"), ScoreSourcePreference.OMDB),
                new ExecuteWatchlistOperationUseCase(
                        wlRepo, subRepo, virtualPort, null, mediaRepo, userRepo, reviewRepo, null,
                        tx, clock, RegionCode.of("ES"), ScoreSourcePreference.OMDB),
                new PatchWatchlistItemsUseCase(
                        new BatchAddWatchlistItemsUseCase(wlRepo, mediaRepo, tx, clock),
                        new BatchRemoveWatchlistItemsUseCase(wlRepo, tx, clock),
                        tx),
                authContext,
                ScoreSourcePreference.OMDB
        ).registerRoutes(app);
        app.start(0);

        String base = "http://localhost:" + app.port();
        try {
            HttpClient guestClient = HttpClient.newHttpClient();
            HttpResponse<String> unauthPreview = postJson(
                    guestClient,
                    base + "/api/watchlists/operations/preview",
                    "{\"mode\":\"COPY\",\"sourceA\":\"virtual:seen\"}"
            );
            assertThat(unauthPreview.statusCode()).isEqualTo(401);

            HttpClient aliceClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            register(aliceClient, base, "alice_ops", "Password123!");
            User alice = userRepo.findByName("alice_ops").orElseThrow();

            User bob = User.register("bob_ops", "hash", T0);
            userRepo.save(bob);
            Watchlist bobPrivate = Watchlist.create(bob.id(), "Bob Private", List.of(m1.id()), T0);
            Watchlist official = Watchlist.createOfficial(bob.id(), "Official", List.of(m2.id(), m3.id()), T0);
            Watchlist aliceList = Watchlist.create(alice.id(), "Alice Base", List.of(m1.id(), m2.id()), T0);
            wlRepo.save(bobPrivate);
            wlRepo.save(official);
            wlRepo.save(aliceList);

            HttpResponse<String> forbiddenSource = postJson(
                    aliceClient,
                    base + "/api/watchlists/operations/preview",
                    "{\"mode\":\"COPY\",\"sourceA\":\"" + bobPrivate.id().value() + "\"}"
            );
            assertThat(forbiddenSource.statusCode()).isEqualTo(403);

            HttpResponse<String> previewRes = postJson(
                    aliceClient,
                    base + "/api/watchlists/operations/preview",
                    "{\"mode\":\"UNION\",\"sourceA\":\"" + aliceList.id().value()
                            + "\",\"sourceB\":\"" + official.id().value() + "\"}"
            );
            assertThat(previewRes.statusCode()).isEqualTo(200);
            assertThat(previewRes.headers().firstValue("Cache-Control")).hasValue("no-store");
            JsonNode previewJson = MAPPER.readTree(previewRes.body());
            assertThat(previewJson.get("newItemCount").asInt()).isEqualTo(3);

            HttpResponse<String> applyNewRes = postJson(
                    aliceClient,
                    base + "/api/watchlists/operations/apply",
                    "{\"mode\":\"UNION\",\"sourceA\":\"" + aliceList.id().value()
                            + "\",\"sourceB\":\"" + official.id().value()
                            + "\",\"newWatchlistName\":\"Combined Sci-Fi\"}"
            );
            assertThat(applyNewRes.statusCode()).isEqualTo(201);
            JsonNode applyNewJson = MAPPER.readTree(applyNewRes.body());
            assertThat(applyNewJson.get("createdNewWatchlist").asBoolean()).isTrue();
            assertThat(applyNewJson.get("watchlist").get("itemCount").asInt()).isEqualTo(3);

            HttpResponse<String> applyExistingRes = postJson(
                    aliceClient,
                    base + "/api/watchlists/operations/apply",
                    "{\"mode\":\"COPY\",\"sourceA\":\"" + official.id().value()
                            + "\",\"targetWatchlistId\":\"" + aliceList.id().value() + "\"}"
            );
            assertThat(applyExistingRes.statusCode()).isEqualTo(200);
            JsonNode applyExistingJson = MAPPER.readTree(applyExistingRes.body());
            assertThat(applyExistingJson.get("createdNewWatchlist").asBoolean()).isFalse();
            assertThat(applyExistingJson.get("addedMediaIds")).hasSize(1);
            assertThat(applyExistingJson.get("addedMediaIds").get(0).asText()).isEqualTo(m3.id().value().toString());
            assertThat(applyExistingJson.get("skippedDuplicateCount").asInt()).isEqualTo(1);

            HttpResponse<String> batchRemoveRes = patchJson(
                    aliceClient,
                    base + "/api/watchlists/" + aliceList.id().value() + "/items",
                    "{\"remove\":[\"" + m3.id().value() + "\"]}"
            );
            assertThat(batchRemoveRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(batchRemoveRes.body()).get("totalItems").asInt()).isEqualTo(2);

            HttpResponse<String> batchAddRes = patchJson(
                    aliceClient,
                    base + "/api/watchlists/" + aliceList.id().value() + "/items",
                    "{\"add\":[\"" + m3.id().value() + "\"]}"
            );
            assertThat(batchAddRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(batchAddRes.body()).get("totalItems").asInt()).isEqualTo(3);

            HttpResponse<String> forbiddenTarget = patchJson(
                    aliceClient,
                    base + "/api/watchlists/" + official.id().value() + "/items",
                    "{\"add\":[\"" + m1.id().value() + "\"]}"
            );
            assertThat(forbiddenTarget.statusCode()).isEqualTo(403);
        } finally {
            app.stop();
        }
    }

    private static void register(HttpClient client, String base, String username, String password) throws Exception {
        HttpResponse<String> res = postJson(
                client,
                base + "/api/auth/register",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"
        );
        assertThat(res.statusCode()).isEqualTo(201);
    }

    private static HttpResponse<String> postJson(HttpClient client, String url, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> patchJson(HttpClient client, String url, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static MediaItem media(String imdbId, String title, int year) {
        return MediaItem.builder(MediaId.random(), title, MediaType.MOVIE)
                .imdbId(new ImdbId(imdbId))
                .originalTitle(title)
                .director("Director")
                .releaseYear(new ReleaseYear(year))
                .imdbRating(Rating.of("8.5"))
                .imdbVotes(100_000)
                .runtimeMinutes(120)
                .originalLanguage("en")
                .originCountry("US")
                .rated("PG-13")
                .genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(T0)
                .build();
    }
}
