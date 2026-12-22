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

        new RateLimitFilter(15, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/friends/requests", "/api/friends/code/regenerate");

        new RateLimitFilter(20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS)
                .register(app, "/api/watchlists/subscribe");

        new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("GET"))
                .register(
                        app,
                        "/api/watchlists/public",
                        "/api/watchlists/public/search",
                        "/api/watchlists/public/tag-tree",
                        "/api/tags/watchlist",
                        "/api/tags/community",
                        "/api/watchlists/{watchlistId}/items",
                        "/api/watchlists/{watchlistId}/direct-shares",
                        "/api/watchlists/{watchlistId}/media/{mediaId}/creator-review",
                        "/api/watchlists/{watchlistId}/room",
                        "/api/friends",
                        "/api/media/{mediaId}/details");

        new RateLimitFilter(
                30, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST", "PUT", "PATCH", "DELETE"))
                .register(
                        app,
                        "/api/watchlists",
                        "/api/watchlists/live",
                        "/api/watchlists/{watchlistId}",
                        "/api/watchlists/{watchlistId}/live",
                        "/api/watchlists/{watchlistId}/subscribe",
                        "/api/watchlists/{watchlistId}/direct-shares",
                        "/api/watchlists/{watchlistId}/direct-shares/me",
                        "/api/watchlists/{watchlistId}/direct-shares/{recipientUserId}",
                        "/api/watchlists/{watchlistId}/room/settings",
                        "/api/watchlists/{watchlistId}/room/suggestions/{suggestionId}",
                        "/api/watchlists/{watchlistId}/room/comments/{commentId}",
                        "/api/watchlists/{watchlistId}/clone",
                        "/api/watchlists/{watchlistId}/pin",
                        "/api/watchlists/{watchlistId}/restore",
                        "/api/watchlists/{watchlistId}/items",
                        "/api/watchlists/{watchlistId}/items/{mediaId}",
                        "/api/watchlists/operations/preview",
                        "/api/friends/requests/{requesterUserId}/accept",
                        "/api/friends/requests/{requesterUserId}/decline",
                        "/api/friends/{otherUserId}",
                        "/api/media/{mediaId}/watchlists",
                        "/api/users/me/watch-status/{mediaId}");

        new RateLimitFilter(
                15, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(
                        app,
                        "/api/watchlists/{watchlistId}/room/suggestions",
                        "/api/watchlists/{watchlistId}/room/comments");

        new RateLimitFilter(
                40, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(
                        app,
                        "/api/watchlists/{watchlistId}/room/suggestions/{suggestionId}/vote",
                        "/api/watchlists/{watchlistId}/like");

        new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"))
                .register(app, "/api/media/{mediaId}/tags");

        new RateLimitFilter(
                40, Duration.ofMinutes(1), clock, trustProxy, RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("PUT", "DELETE"))
                .register(app, "/api/media/{mediaId}/tags/{slug}/vote");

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
                        "/api/watchlists/import",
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
