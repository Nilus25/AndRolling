package com.imdbselector.infrastructure.adapter.in.http;

import io.javalin.Javalin;

public final class SecurityHeaders {
    private SecurityHeaders() {
    }

    public static void register(Javalin app) {
        app.after(ctx -> {
            ctx.header("X-Content-Type-Options", "nosniff");
            ctx.header("X-Frame-Options", "DENY");
            ctx.header("Referrer-Policy", "strict-origin-when-cross-origin");
            ctx.header("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
            if (ctx.path().startsWith("/api/seo/") && !ctx.path().endsWith(".xml")) {
                ctx.header(
                        "Content-Security-Policy",
                        "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' https://image.tmdb.org; base-uri 'self'; frame-ancestors 'none'"
                );
            } else {
                ctx.header("Content-Security-Policy", "default-src 'none'; img-src https://image.tmdb.org; frame-ancestors 'none'");
            }
            String path = ctx.path();
            if (path.startsWith("/api/auth")
                    || path.startsWith("/api/admin")
                    || path.startsWith("/api/users/me")
                    || path.startsWith("/api/friends")
                    || path.contains("/direct-shares")
                    || path.contains("/room")
                    || path.equals("/api/watchlists/live")
                    || (path.startsWith("/api/watchlists/") && (path.endsWith("/live") || path.endsWith("/like")))
                    || (path.startsWith("/api/media/") && (path.contains("/tags") || path.endsWith("/watchlists")))
                    || (path.startsWith("/api/watchlists/") && path.contains("/items") && !"GET".equalsIgnoreCase(ctx.method().name()))) {
                ctx.header("Cache-Control", "no-store");
            }
        });
    }
}
