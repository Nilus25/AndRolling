package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.domain.valueobject.UserId;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.SameSite;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

public final class AuthRequestContext {
    public static final String AUTH_COOKIE = "cr_token";
    public static final String AUTH_USER_ATTR = "authUserId";
    private static final int COOKIE_MAX_AGE_SECONDS = (int) Duration.ofDays(14).toSeconds();

    private final AuthenticateTokenUseCase authenticateToken;
    private final boolean cookieSecure;

    public AuthRequestContext(AuthenticateTokenUseCase authenticateToken, boolean cookieSecure) {
        this.authenticateToken = Objects.requireNonNull(authenticateToken);
        this.cookieSecure = cookieSecure;
    }

    public UserId requireAuthenticatedUser(Context ctx) {
        UserId cached = ctx.attribute(AUTH_USER_ATTR);
        if (cached != null) {
            return cached;
        }
        String token = extractToken(ctx);
        UserId userId = authenticateToken.execute(token);
        ctx.attribute(AUTH_USER_ATTR, userId);
        return userId;
    }

    public Optional<UserId> tryAuthenticatedUser(Context ctx) {
        String token = extractToken(ctx);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(authenticateToken.execute(token));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    public void setAuthCookie(Context ctx, String token) {
        Cookie cookie = new Cookie(AUTH_COOKIE, token, "/", COOKIE_MAX_AGE_SECONDS, cookieSecure, 0, true);
        cookie.setSameSite(SameSite.LAX);
        ctx.cookie(cookie);
    }

    public void clearAuthCookie(Context ctx) {
        Cookie cookie = new Cookie(AUTH_COOKIE, "", "/", 0, cookieSecure, 0, true);
        cookie.setSameSite(SameSite.LAX);
        ctx.cookie(cookie);
    }

    private static String extractToken(Context ctx) {
        String token = ctx.cookie(AUTH_COOKIE);
        if (token != null && !token.isBlank()) {
            return token;
        }
        String header = ctx.header("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring("Bearer ".length()).trim();
        }
        return null;
    }
}
