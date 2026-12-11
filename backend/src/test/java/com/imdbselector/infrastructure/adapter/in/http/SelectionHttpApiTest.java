package com.imdbselector.infrastructure.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SelectionHttpApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void selectsMatchingItemEnforcesPrivateListAccessAndMapsEmptyPoolTo404() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                getDetails,
                authContext
        ).registerRoutes(app);
        new SelectionController(
                TestFixtures.selectRandomMedia(
                        wlRepo, subRepo, mediaRepo, userRepo, noopTx, new CinemaRoulette(new Random(42)), clock),
                authContext
        ).registerRoutes(app);

        MediaItem m1 = MediaItem.builder(MediaId.random(), "Shawshank", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .director("Darabont")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
        MediaItem m2 = MediaItem.builder(MediaId.random(), "Dark Knight", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0468569"))
                .director("Nolan")
                .genres(Set.of(Genre.ACTION))
                .source(MetadataSource.CSV)
                .build();
        mediaRepo.upsertAuthoritative(List.of(m1, m2));

        app.start(0);
        try {
            String base = "http://localhost:" + app.port();
            HttpClient ownerClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpClient otherClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

            ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"OwnerSel\",\"password\":\"password123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            otherClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"OtherSel\",\"password\":\"password123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());

            User owner = userRepo.findByName("OwnerSel").orElseThrow();
            Watchlist wl = wlRepo.save(Watchlist.create(owner.id(), "Mine", List.of(m1.id(), m2.id()), clock.instant()));

            HttpResponse<String> selected = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + wl.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"genres\":[\"Drama\"],\"excludeSeen\":true}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(selected.statusCode()).isEqualTo(200);
            JsonNode body = MAPPER.readTree(selected.body());
            assertThat(body.get("picked").get("id").asText()).isEqualTo(m1.id().value().toString());
            assertThat(body.get("picked").get("imdbId").asText()).isEqualTo("tt0111161");

            HttpResponse<String> quickSearchMatch = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + wl.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"quickSearch\":\"Nolan\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(quickSearchMatch.statusCode()).isEqualTo(200);
            JsonNode quickBody = MAPPER.readTree(quickSearchMatch.body());
            assertThat(quickBody.get("picked").get("id").asText()).isEqualTo(m2.id().value().toString());

            HttpResponse<String> noMatch = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + wl.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"genres\":[\"Western\"]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(noMatch.statusCode()).isEqualTo(404);

            HttpResponse<String> forbidden = otherClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + wl.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(forbidden.statusCode()).isEqualTo(403);
        } finally {
            app.stop();
        }
    }

    @Test
    void allowsGuestSelectionOnPublicWatchlistsAndRejectsPrivateAndShared() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        new SelectionController(
                TestFixtures.selectRandomMedia(
                        wlRepo, subRepo, mediaRepo, userRepo, noopTx, new CinemaRoulette(new Random(42)), clock),
                authContext
        ).registerRoutes(app);

        MediaItem m1 = MediaItem.builder(MediaId.random(), "Shawshank", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .director("Darabont")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
        MediaItem m2 = MediaItem.builder(MediaId.random(), "Dark Knight", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0468569"))
                .director("Nolan")
                .genres(Set.of(Genre.ACTION))
                .source(MetadataSource.CSV)
                .build();
        mediaRepo.upsertAuthoritative(List.of(m1, m2));

        User curator = userRepo.save(User.create("AndRolling"));
        Watchlist publicList = wlRepo.save(Watchlist.createOfficial(
                curator.id(), "Official", List.of(m1.id(), m2.id()), clock.instant()));
        Watchlist privateList = wlRepo.save(Watchlist.create(
                curator.id(), "Private", List.of(m1.id()), clock.instant()));
        Watchlist sharedList = Watchlist.create(
                curator.id(), "Shared", List.of(m1.id()), clock.instant());
        sharedList.changeVisibility(WatchlistVisibility.SHARED, "SHARECODE123456789012345", clock.instant());
        wlRepo.save(sharedList);

        app.start(0);
        try {
            String base = "http://localhost:" + app.port();
            HttpClient guestClient = HttpClient.newHttpClient();

            HttpResponse<String> guestPublicSpin = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + publicList.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"excludeSeen\":true}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestPublicSpin.statusCode()).isEqualTo(200);
            JsonNode body = MAPPER.readTree(guestPublicSpin.body());
            assertThat(body.get("picked").get("id").asText())
                    .isIn(m1.id().value().toString(), m2.id().value().toString());
            assertThat(body.get("picked").get("imdbId").asText()).isIn("tt0111161", "tt0468569");
            assertThat(body.get("reelCandidates")).isNotEmpty();

            HttpResponse<String> guestPrivateSpin = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + privateList.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestPrivateSpin.statusCode()).isEqualTo(403);

            HttpResponse<String> guestSharedSpin = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + sharedList.id().value() + "/select"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestSharedSpin.statusCode()).isEqualTo(403);
        } finally {
            app.stop();
        }
    }
}
