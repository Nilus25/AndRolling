package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TokenClaims;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityHardeningTest {

    @Test
    void rateLimiterIgnoresSpoofedHeadersWhenUntrustedAndUsesRightmostWhenTrusted() throws Exception {
        Javalin untrustedApp = Javalin.create();
        new RateLimitFilter(2, Duration.ofMinutes(1), Clock.systemUTC(), false, 100)
                .register(untrustedApp, "/api/auth/login");
        untrustedApp.post("/api/auth/login", ctx -> ctx.status(200));
        untrustedApp.start(0);

        Javalin trustedApp = Javalin.create();
        new RateLimitFilter(2, Duration.ofMinutes(1), Clock.systemUTC(), true, 2)
                .register(trustedApp, "/api/auth/login");
        trustedApp.post("/api/auth/login", ctx -> ctx.status(200));
        trustedApp.start(0);

        try {
            HttpClient client = HttpClient.newHttpClient();
            String untrustedUrl = "http://localhost:" + untrustedApp.port() + "/api/auth/login";
            for (int i = 0; i < 2; i++) {
                HttpResponse<String> ok = client.send(
                        HttpRequest.newBuilder(URI.create(untrustedUrl))
                                .header("X-Real-IP", "1.2.3." + i)
                                .header("X-Forwarded-For", "5.6.7." + i)
                                .POST(HttpRequest.BodyPublishers.noBody())
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(ok.statusCode()).isEqualTo(200);
            }
            HttpResponse<String> blockedDespiteSpoof = client.send(
                    HttpRequest.newBuilder(URI.create(untrustedUrl))
                            .header("X-Real-IP", "9.9.9.9")
                            .header("X-Forwarded-For", "8.8.8.8")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(blockedDespiteSpoof.statusCode()).isEqualTo(429);

            String trustedUrl = "http://localhost:" + trustedApp.port() + "/api/auth/login";
            HttpResponse<String> p1 = client.send(
                    HttpRequest.newBuilder(URI.create(trustedUrl))
                            .header("X-Forwarded-For", "198.51.100.1, 203.0.113.10")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> p2 = client.send(
                    HttpRequest.newBuilder(URI.create(trustedUrl))
                            .header("X-Forwarded-For", "198.51.100.2, 203.0.113.10")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(p1.statusCode()).isEqualTo(200);
            assertThat(p2.statusCode()).isEqualTo(200);

            HttpResponse<String> p3 = client.send(
                    HttpRequest.newBuilder(URI.create(trustedUrl))
                            .header("X-Forwarded-For", "198.51.100.99, 203.0.113.10")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(p3.statusCode()).isEqualTo(429);

            HttpResponse<String> secondIp = client.send(
                    HttpRequest.newBuilder(URI.create(trustedUrl))
                            .header("X-Forwarded-For", "203.0.113.20")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(secondIp.statusCode()).isEqualTo(200);

            HttpResponse<String> thirdIpExceedsCap = client.send(
                    HttpRequest.newBuilder(URI.create(trustedUrl))
                            .header("X-Forwarded-For", "203.0.113.30")
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(thirdIpExceedsCap.statusCode()).isEqualTo(429);
        } finally {
            untrustedApp.stop();
            trustedApp.stop();
        }
    }

    @Test
    void sanitizesInvalidTraceIdHeaders() {
        assertThat(HttpObservability.resolveTraceId("valid-trace_123")).isEqualTo("valid-trace_123");
        String forged = HttpObservability.resolveTraceId("bad\r\nforged-log-line");
        assertThat(forged).matches("^[A-Za-z0-9_-]{12}$");
        String tooLong = HttpObservability.resolveTraceId("a".repeat(65));
        assertThat(tooLong).matches("^[A-Za-z0-9_-]{12}$");
    }

    @Test
    void jwtTokenAdapterUsesInjectedClockForExpiration() {
        Instant issueTime = Instant.parse("2026-11-29T10:00:00Z");
        Clock issueClock = Clock.fixed(issueTime, ZoneOffset.UTC);
        JwtTokenAdapter issuer = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", issueClock, Duration.ofMinutes(30));

        UserId userId = UserId.random();
        String token = issuer.issueToken(userId, "Nil", 2);

        Optional<TokenClaims> valid = issuer.verifyToken(token);
        assertThat(valid).contains(new TokenClaims(userId, 2));

        Clock expiredClock = Clock.fixed(issueTime.plus(Duration.ofMinutes(31)), ZoneOffset.UTC);
        JwtTokenAdapter expiredVerifier = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", expiredClock, Duration.ofMinutes(30));
        assertThat(expiredVerifier.verifyToken(token)).isEmpty();
    }

    @Test
    void loginRunsDummyPasswordCheckForUnknownUsersAndBcryptHandlesMalformedHashes() {
        AtomicInteger matchCalls = new AtomicInteger();
        PasswordHasherPort countingHasher = new PasswordHasherPort() {
            @Override
            public String hash(String rawPassword) {
                return "hash";
            }

            @Override
            public boolean matches(String rawPassword, String passwordHash) {
                matchCalls.incrementAndGet();
                return false;
            }
        };
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", Clock.systemUTC(), Duration.ofHours(1));
        LoginUserUseCase loginUseCase = new LoginUserUseCase(new InMemoryUserRepository(), countingHasher, tokenPort);

        assertThatThrownBy(() -> loginUseCase.execute("nonexistent", "somepassword"))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(matchCalls.get()).isEqualTo(1);

        BcryptPasswordHasher realHasher = new BcryptPasswordHasher();
        assertThat(realHasher.matches("secret123", "not-a-bcrypt-hash")).isFalse();
    }

    @Test
    void rateLimiterEnforcesConfiguredGetMethodsAndBucketsByMatchedRoutePattern() throws Exception {
        Javalin app = Javalin.create();
        new RateLimitFilter(2, Duration.ofMinutes(1), Clock.systemUTC(), Set.of("GET"))
                .register(app, "/api/watchlists/{watchlistId}/items");
        app.get("/api/watchlists/{watchlistId}/items", ctx -> ctx.status(200));
        app.post("/api/watchlists/{watchlistId}/items", ctx -> ctx.status(200));
        app.start(0);

        try {
            HttpClient client = HttpClient.newHttpClient();
            String base = "http://localhost:" + app.port() + "/api/watchlists/";

            HttpResponse<String> first = client.send(
                    HttpRequest.newBuilder(URI.create(base + UUID.randomUUID() + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(first.statusCode()).isEqualTo(200);

            HttpResponse<String> second = client.send(
                    HttpRequest.newBuilder(URI.create(base + UUID.randomUUID() + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(second.statusCode()).isEqualTo(200);

            HttpResponse<String> thirdDifferentUuidStillThrottled = client.send(
                    HttpRequest.newBuilder(URI.create(base + UUID.randomUUID() + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(thirdDifferentUuidStillThrottled.statusCode()).isEqualTo(429);

            HttpResponse<String> postNotRateLimited = client.send(
                    HttpRequest.newBuilder(URI.create(base + UUID.randomUUID() + "/items"))
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(postNotRateLimited.statusCode()).isEqualTo(200);
        } finally {
            app.stop();
        }
    }

    @Test
    void securityHeadersSetNoStoreOnAuthAdminAndUserMeRoutes() throws Exception {
        Javalin app = Javalin.create();
        SecurityHeaders.register(app);
        app.get("/api/admin/overview", ctx -> ctx.status(200));
        app.get("/api/users/me/export", ctx -> ctx.status(200));
        app.get("/api/media/catalog", ctx -> ctx.status(200));
        app.start(0);

        try {
            HttpClient client = HttpClient.newHttpClient();
            String base = "http://localhost:" + app.port();

            HttpResponse<String> adminResp = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/admin/overview")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(adminResp.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> userExportResp = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/export")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(userExportResp.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> publicCatalogResp = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/media/catalog")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(publicCatalogResp.headers().firstValue("Cache-Control")).isEmpty();
        } finally {
            app.stop();
        }
    }
}
