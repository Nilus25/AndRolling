package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class HttpApiTest {

    @Test
    void registersLogsInRevokesTokensAndProtectsEndpoints() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", Clock.systemUTC(), Duration.ofHours(1));
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        AuthenticateTokenUseCase authenticateToken = new AuthenticateTokenUseCase(tokenPort, userRepo);
        AuthRequestContext authContext = new AuthRequestContext(authenticateToken, false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        SecurityHeaders.register(app);
        new RateLimitFilter(5, Duration.ofMinutes(1), Clock.systemUTC()).register(app, "/api/auth/login");

        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                getDetails,
                authContext
        ).registerRoutes(app);

        new UserController(
                getDetails,
                new ExportUserDataUseCase(userRepo, watchlistRepo, subRepo, mediaRepo, Clock.systemUTC()),
                new UpdateQueryFlavorUseCase(userRepo, noopTx),
                new DeleteUserUseCase(userRepo, watchlistRepo, subRepo, noopTx),
                new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, Clock.systemUTC()),
                new UnmarkMediaSeenUseCase(userRepo, noopTx),
                new StartMediaProgressUseCase(userRepo, mediaRepo, noopTx, Clock.systemUTC()),
                new ClearMediaProgressUseCase(userRepo, noopTx),
                authContext,
                Clock.systemUTC()
        ).registerRoutes(app);

        app.get("/api/boom", ctx -> {
            throw new IllegalStateException("secret SQL connection string leaked");
        });

        app.start(0);
        try {
            HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            String base = "http://localhost:" + app.port();

            HttpResponse<String> unauth = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(unauth.statusCode()).isEqualTo(401);
            assertThat(unauth.headers().firstValue("Content-Security-Policy"))
                    .contains("default-src 'none'; img-src https://image.tmdb.org; frame-ancestors 'none'");

            MediaId seriesId = MediaId.random();
            MediaId movieId = MediaId.random();
            mediaRepo.upsertAuthoritative(java.util.List.of(
                    new MediaItem(seriesId, new ImdbId("tt0903747"), "Breaking Bad", "Gilligan", null, null, MediaType.TV_SERIES, null, java.util.Set.of(Genre.DRAMA), MetadataSource.CSV),
                    new MediaItem(movieId, new ImdbId("tt0111161"), "Shawshank", "Darabont", null, null, MediaType.MOVIE, null, java.util.Set.of(Genre.DRAMA), MetadataSource.CSV)
            ));

            HttpResponse<String> unauthProgress = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/progress/" + seriesId.value()))
                            .PUT(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(unauthProgress.statusCode()).isEqualTo(401);

            HttpResponse<String> shortPassword = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"ShortPwd\",\"password\":\"1234567\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(shortPassword.statusCode()).isEqualTo(400);

            HttpRequest registerReq = HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"Nil\",\"password\":\"secret123\"}"))
                    .build();

            HttpResponse<String> registered = client.send(registerReq, HttpResponse.BodyHandlers.ofString());
            assertThat(registered.statusCode()).isEqualTo(201);
            assertThat(registered.headers().firstValue("X-Trace-Id")).isPresent();
            assertThat(registered.headers().firstValue("Cache-Control")).contains("no-store");

            String initialCookie = registered.headers().firstValue("Set-Cookie").orElseThrow();
            String initialToken = extractCookieValue(initialCookie);

            HttpResponse<String> duplicate = client.send(registerReq, HttpResponse.BodyHandlers.ofString());
            assertThat(duplicate.statusCode()).isEqualTo(409);
            assertThat(duplicate.body()).contains("\"code\":\"CONFLICT\"");

            HttpResponse<String> me = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(me.statusCode()).isEqualTo(200);
            assertThat(me.body()).contains("\"name\":\"Nil\"");
            assertThat(me.body()).contains("\"queryFlavor\":\"NETFLIX_AND_CHILL\"");
            assertThat(me.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
            assertThat(me.headers().firstValue("X-Frame-Options")).contains("DENY");
            assertThat(me.headers().firstValue("Content-Security-Policy"))
                    .contains("default-src 'none'; img-src https://image.tmdb.org; frame-ancestors 'none'");

            HttpResponse<String> nonEpisodic = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/progress/" + movieId.value()))
                            .PUT(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(nonEpisodic.statusCode()).isEqualTo(422);

            HttpResponse<String> started = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/progress/" + seriesId.value()))
                            .PUT(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(started.statusCode()).isEqualTo(204);
            assertThat(started.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> cleared = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/progress/" + seriesId.value()))
                            .DELETE()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(cleared.statusCode()).isEqualTo(204);
            assertThat(cleared.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> malformedJson = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/preferences"))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{bad-json"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(malformedJson.statusCode()).isEqualTo(400);
            assertThat(malformedJson.body()).contains("\"code\":\"BAD_REQUEST\"");

            HttpResponse<String> prefRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/preferences"))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"queryFlavor\":\"CINEPHILE\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(prefRes.statusCode()).isEqualTo(200);
            assertThat(prefRes.body()).contains("\"queryFlavor\":\"CINEPHILE\"");

            HttpResponse<String> exportRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/export")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(exportRes.statusCode()).isEqualTo(200);
            assertThat(exportRes.headers().firstValue("Content-Disposition").orElse(""))
                    .contains("attachment; filename=\"cinema-roulette-backup-");
            assertThat(exportRes.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(exportRes.body()).contains("\"username\":\"Nil\"");
            assertThat(exportRes.body()).doesNotContain("passwordHash");

            HttpResponse<String> badPwdChange = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/password"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"currentPassword\":\"wrong\",\"newPassword\":\"newsecret123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(badPwdChange.statusCode()).isEqualTo(401);

            HttpResponse<String> okPwdChange = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/password"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"currentPassword\":\"secret123\",\"newPassword\":\"newsecret123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(okPwdChange.statusCode()).isEqualTo(204);
            assertThat(okPwdChange.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> revokedAfterPwdChange = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me"))
                            .header("Authorization", "Bearer " + initialToken)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(revokedAfterPwdChange.statusCode()).isEqualTo(401);

            HttpResponse<String> loginNew = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"Nil\",\"password\":\"newsecret123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(loginNew.statusCode()).isEqualTo(200);

            String loginToken = extractCookieValue(loginNew.headers().firstValue("Set-Cookie").orElseThrow());
            HttpResponse<String> logoutRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/logout"))
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(logoutRes.statusCode()).isEqualTo(204);

            HttpResponse<String> revokedAfterLogout = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me"))
                            .header("Authorization", "Bearer " + loginToken)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(revokedAfterLogout.statusCode()).isEqualTo(401);

            HttpRequest badLogin = HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"Nil\",\"password\":\"wrongpass\"}"))
                    .build();
            for (int i = 0; i < 4; i++) {
                HttpResponse<String> attempt = client.send(badLogin, HttpResponse.BodyHandlers.ofString());
                assertThat(attempt.statusCode()).isEqualTo(401);
            }
            HttpResponse<String> throttled = client.send(badLogin, HttpResponse.BodyHandlers.ofString());
            assertThat(throttled.statusCode()).isEqualTo(429);
            assertThat(throttled.headers().firstValue("Retry-After")).isPresent();

            HttpResponse<String> boom = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/boom")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(boom.statusCode()).isEqualTo(500);
            assertThat(boom.body()).contains("\"code\":\"INTERNAL_ERROR\"");
            assertThat(boom.body()).doesNotContain("secret SQL connection string");
        } finally {
            app.stop();
        }
    }

    private static String extractCookieValue(String setCookieHeader) {
        int eq = setCookieHeader.indexOf('=');
        int semi = setCookieHeader.indexOf(';');
        return setCookieHeader.substring(eq + 1, semi > eq ? semi : setCookieHeader.length());
    }
}
