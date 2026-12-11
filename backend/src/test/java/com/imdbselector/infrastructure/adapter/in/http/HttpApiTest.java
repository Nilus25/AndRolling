package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.seo.GetSitemapUseCase;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryUserTagVoteRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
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
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HttpApiTest {

    @Test
    void registersLogsInRevokesTokensAndProtectsEndpoints() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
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
                new ExportUserDataUseCase(
                        userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo, Clock.systemUTC()),
                new ImportUserDataUseCase(
                        userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo, mediaRepo, null, noopTx, Clock.systemUTC()),
                new ImportImdbRatingsUseCase(
                        userRepo, mediaRepo, reviewRepo, new OpenCsvWatchlistParser(), null, null, noopTx, Clock.systemUTC()),
                null,
                new UpdateQueryFlavorUseCase(userRepo, noopTx),
                new DeleteUserUseCase(userRepo, watchlistRepo, subRepo, noopTx),
                new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, Clock.systemUTC()),
                new UnmarkMediaSeenUseCase(userRepo, noopTx),
                new StartMediaProgressUseCase(userRepo, mediaRepo, noopTx, Clock.systemUTC()),
                new ClearMediaProgressUseCase(userRepo, noopTx),
                new UpdateUserPreferencesUseCase(userRepo),
                new UpdateUserSubscriptionsUseCase(userRepo),
                authContext,
                Clock.systemUTC(),
                5L * 1024 * 1024,
                UserController.DEFAULT_MAX_LETTERBOXD_ZIP_BYTES
        ).registerRoutes(app);

        app.get("/api/boom", ctx -> {
            throw new IllegalStateException("secret SQL connection string leaked");
        });

        app.start(0);
        try {
            HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            String base = "http://localhost:" + app.port();

            HttpResponse<String> unauth = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(unauth.statusCode()).isEqualTo(401);
            assertThat(unauth.headers().firstValue("Content-Security-Policy"))
                    .contains("default-src 'none'; img-src https://image.tmdb.org; frame-ancestors 'none'");

            MediaId seriesId = MediaId.random();
            MediaId movieId = MediaId.random();
            mediaRepo.upsertAuthoritative(java.util.List.of(
                    MediaItem.builder(seriesId, "Breaking Bad", MediaType.TV_SERIES)
                            .imdbId(new ImdbId("tt0903747"))
                            .director("Gilligan")
                            .genres(java.util.Set.of(Genre.DRAMA))
                            .source(MetadataSource.CSV)
                            .build(),
                    MediaItem.builder(movieId, "Shawshank", MediaType.MOVIE)
                            .imdbId(new ImdbId("tt0111161"))
                            .director("Darabont")
                            .genres(java.util.Set.of(Genre.DRAMA))
                            .source(MetadataSource.CSV)
                            .build()
            ));

            HttpResponse<String> unauthProgress = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + seriesId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"IN_PROGRESS\"}"))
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
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(me.statusCode()).isEqualTo(200);
            assertThat(me.body()).contains("\"name\":\"Nil\"");
            assertThat(me.body()).contains("\"queryFlavor\":\"NETFLIX_AND_CHILL\"");
            assertThat(me.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
            assertThat(me.headers().firstValue("X-Frame-Options")).contains("DENY");
            assertThat(me.headers().firstValue("Content-Security-Policy"))
                    .contains("default-src 'none'; img-src https://image.tmdb.org; frame-ancestors 'none'");

            HttpResponse<String> invalidStatus = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + movieId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"INVALID\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(invalidStatus.statusCode()).isEqualTo(400);

            HttpResponse<String> nonEpisodic = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + movieId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"IN_PROGRESS\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(nonEpisodic.statusCode()).isEqualTo(422);

            HttpResponse<String> started = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + seriesId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"IN_PROGRESS\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(started.statusCode()).isEqualTo(200);
            assertThat(started.body()).contains("\"inProgressCount\":1");
            assertThat(started.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> cleared = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + seriesId.value()))
                            .DELETE()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(cleared.statusCode()).isEqualTo(200);
            assertThat(cleared.body()).contains("\"inProgressCount\":0");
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

            HttpResponse<String> markSeenRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + movieId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"SEEN\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(markSeenRes.statusCode()).isEqualTo(200);

            HttpResponse<String> restartSeriesRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + seriesId.value()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"IN_PROGRESS\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(restartSeriesRes.statusCode()).isEqualTo(200);

            HttpResponse<String> exportRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/export")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(exportRes.statusCode()).isEqualTo(200);
            assertThat(exportRes.headers().firstValue("Content-Disposition").orElse(""))
                    .contains("attachment; filename=\"androlling-backup-");
            assertThat(exportRes.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(exportRes.body()).contains("\"schemaVersion\":2");
            assertThat(exportRes.body()).contains("\"username\":\"Nil\"");
            assertThat(exportRes.body()).doesNotContain("passwordHash");

            HttpClient restoreClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpResponse<String> registerClone = restoreClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"RebuiltUser\",\"password\":\"secret123\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(registerClone.statusCode()).isEqualTo(201);

            HttpResponse<String> previewRes = restoreClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/import/preview?overwriteConflicts=false"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(exportRes.body()))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(previewRes.statusCode()).isEqualTo(200);
            assertThat(previewRes.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(previewRes.body()).contains("\"dryRun\":true");
            assertThat(previewRes.body()).contains("\"preferencesWillUpdate\":true");
            assertThat(previewRes.body()).contains("\"watchStatusToAdd\":2");

            HttpResponse<String> importRes = restoreClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/import?overwriteConflicts=false"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(exportRes.body()))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(importRes.statusCode()).isEqualTo(200);
            assertThat(importRes.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(importRes.body()).contains("\"dryRun\":false");
            assertThat(importRes.body()).contains("\"watchStatusToAdd\":2");

            HttpResponse<String> rebuiltMe = restoreClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(rebuiltMe.statusCode()).isEqualTo(200);
            assertThat(rebuiltMe.body()).contains("\"queryFlavor\":\"CINEPHILE\"");
            assertThat(rebuiltMe.body()).contains("\"Breaking Bad\"");
            assertThat(rebuiltMe.body()).contains("\"Shawshank\"");

            HttpResponse<String> badVersionRes = restoreClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/import/preview"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"schemaVersion\":99}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(badVersionRes.statusCode()).isEqualTo(400);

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
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me"))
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
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me"))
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

    @Test
    void servesSeoPagesAndSitemapsWithoutLeakingPrivateWatchlists() throws Exception {
        MediaId matrixId = new MediaId(UUID.fromString("55555555-5555-4555-8555-555555555555"));
        WatchlistId publicId = new WatchlistId(UUID.fromString("66666666-6666-4666-8666-666666666666"));
        WatchlistId privateId = new WatchlistId(UUID.fromString("77777777-7777-4777-8777-777777777777"));

        MediaItem matrix = new MediaItem(
                matrixId,
                new ImdbId("tt0133093"),
                603L,
                "The Matrix",
                "The Matrix",
                "Lana Wachowski",
                new ReleaseYear(1999),
                com.imdbselector.domain.valueobject.Rating.of(8.7),
                2000000,
                null,
                null,
                null,
                null,
                136,
                MediaType.MOVIE,
                "/matrix.jpg",
                "en",
                "US",
                "R",
                "Reality check.",
                "https://www.imdb.com/title/tt0133093/",
                Set.of(Genre.SCI_FI),
                MetadataSource.CSV,
                null,
                java.math.BigDecimal.ZERO,
                0,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        MediaDetails details = new MediaDetails(matrix, null, List.of(), List.of(), List.of(), null, List.of());

        CatalogSeoReadPort seoReadPort = new CatalogSeoReadPort() {
            @Override
            public long countIndexableMedia() {
                return 1L;
            }

            @Override
            public List<SitemapMediaEntry> findSitemapMediaPage(int offset, int limit) {
                return offset == 0
                        ? List.of(new SitemapMediaEntry(matrixId, "The Matrix", new ReleaseYear(1999), Instant.parse("2026-06-01T00:00:00Z")))
                        : List.of();
            }

            @Override
            public List<SitemapWatchlistEntry> findSitemapPublicWatchlists() {
                return List.of(new SitemapWatchlistEntry(publicId, "Official Picks", Instant.parse("2026-06-02T00:00:00Z")));
            }

            @Override
            public Optional<PublicWatchlistSeoDetails> findPublicWatchlistDetails(WatchlistId id, int previewLimit) {
                if (!id.equals(publicId)) {
                    return Optional.empty();
                }
                return Optional.of(new PublicWatchlistSeoDetails(
                        publicId,
                        "Official Picks",
                        true,
                        Instant.parse("2026-06-02T00:00:00Z"),
                        1,
                        List.of(new PublicWatchlistPreviewItem(matrixId, "The Matrix", new ReleaseYear(1999), "/matrix.jpg", MediaType.MOVIE))
                ));
            }
        };

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        SecurityHeaders.register(app);
        new SeoController(
                new GetSitemapUseCase(seoReadPort, "https://androlling.duckdns.org", false),
                new RenderPublicSeoPageUseCase(
                        (id, region) -> id.equals(matrixId) ? Optional.of(details) : Optional.empty(),
                        seoReadPort,
                        "https://androlling.duckdns.org",
                        false
                )
        ).registerRoutes(app);

        app.start(0);
        String base = "http://localhost:" + app.port();
        HttpClient client = HttpClient.newHttpClient();
        try {
            HttpResponse<String> indexRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/seo/sitemap.xml")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(indexRes.statusCode()).isEqualTo(200);
            assertThat(indexRes.body()).contains("https://androlling.duckdns.org/sitemap-titles-0.xml");

            HttpResponse<String> shardRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/seo/sitemap-titles/0.xml")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(shardRes.statusCode()).isEqualTo(200);
            assertThat(shardRes.body()).contains("/title/the-matrix-1999-" + matrixId.value());

            HttpResponse<String> titleRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/seo/title/the-matrix-1999-" + matrixId.value())).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(titleRes.statusCode()).isEqualTo(200);
            assertThat(titleRes.headers().firstValue("Content-Security-Policy").orElse(""))
                    .contains("style-src 'unsafe-inline'");
            assertThat(titleRes.body()).contains("<meta property=\"og:title\" content=\"The Matrix (1999)");

            HttpResponse<String> publicListRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/seo/ca/watchlist/" + publicId.value())).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(publicListRes.statusCode()).isEqualTo(200);
            assertThat(publicListRes.body()).contains("Official Picks");

            HttpResponse<String> privateListRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/seo/watchlist/secret-" + privateId.value())).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(privateListRes.statusCode()).isEqualTo(404);
            assertThat(privateListRes.body()).contains("noindex, nofollow");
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
