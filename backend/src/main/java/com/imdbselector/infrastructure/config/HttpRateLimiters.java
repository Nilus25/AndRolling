package com.imdbselector.infrastructure.config;

import com.imdbselector.infrastructure.adapter.in.http.RateLimitFilter;
import io.javalin.Javalin;

import java.time.Clock;
import java.time.Duration;
import java.util.Set;

final class HttpRateLimiters {
    private HttpRateLimiters() {
    }

    static void register(Javalin app, SecuritySettings settings, Clock clock) {
        boolean trustProxy = settings.trustProxy();

        new RateLimitFilter(10, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS)
                .register(app, "/api/auth/login", "/api/auth/register", "/api/auth/password");

        new RateLimitFilter(20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS)
                .register(app, "/api/watchlists/subscribe");

        new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("GET"))
                .register(
                        app,
                        "/api/watchlists/public",
                        "/api/watchlists/public/search",
                        "/api/tags/watchlist",
                        "/api/watchlists/{watchlistId}/items",
                        "/api/media/{mediaId}/details");

        new RateLimitFilter(
                30, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST", "PUT", "PATCH", "DELETE"))
                .register(
                        app,
                        "/api/watchlists/{watchlistId}",
                        "/api/watchlists/{watchlistId}/visibility",
                        "/api/watchlists/{watchlistId}/subscribe",
                        "/api/watchlists/{watchlistId}/clone",
                        "/api/watchlists/{watchlistId}/pin",
                        "/api/watchlists/{watchlistId}/tags",
                        "/api/watchlists/{watchlistId}/restore",
                        "/api/watchlists/empty",
                        "/api/watchlists/{watchlistId}/items",
                        "/api/watchlists/{watchlistId}/items/{mediaId}",
                        "/api/watchlists/{watchlistId}/items/batch-add",
                        "/api/watchlists/{watchlistId}/items/batch-remove",
                        "/api/watchlists/operations/preview",
                        "/api/media/{mediaId}/watchlists");

        new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/watchlists/operations/apply");

        new RateLimitFilter(
                40, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("GET"))
                .register(app, "/api/media/search", "/api/media/catalog");

        new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/media/resolve-tmdb");

        new RateLimitFilter(
                30, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/watchlists/{watchlistId}/select");

        new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("GET"))
                .register(app, "/api/watchlists/{watchlistId}/export", "/api/users/me/export");

        new RateLimitFilter(
                10, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST", "PUT"))
                .register(
                        app,
                        "/api/users/me/import",
                        "/api/users/me/import/preview",
                        "/api/users/me/import/imdb-ratings",
                        "/api/users/me/import/imdb-ratings/preview",
                        "/api/users/me/import/letterboxd",
                        "/api/users/me/import/letterboxd/preview",
                        "/api/watchlists/import/preview",
                        "/api/watchlists",
                        "/api/watchlists/{watchlistId}/import/preview",
                        "/api/watchlists/{watchlistId}/import");

        new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET", "POST", "PUT", "PATCH", "DELETE"))
                .register(app, "/api/admin/*");

        new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/telemetry/events", "/api/telemetry/vitals");

        new RateLimitFilter(
                120, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("GET"))
                .register(app, "/api/seo/*");
    }
}
