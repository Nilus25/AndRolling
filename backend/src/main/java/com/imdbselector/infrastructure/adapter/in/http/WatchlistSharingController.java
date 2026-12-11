package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.Locale;
import java.util.Objects;

public final class WatchlistSharingController {
    private final ChangeWatchlistVisibilityUseCase changeVisibility;
    private final SubscribeWatchlistUseCase subscribeWatchlist;
    private final UnsubscribeWatchlistUseCase unsubscribeWatchlist;
    private final AuthRequestContext authContext;

    public WatchlistSharingController(
            ChangeWatchlistVisibilityUseCase changeVisibility,
            SubscribeWatchlistUseCase subscribeWatchlist,
            UnsubscribeWatchlistUseCase unsubscribeWatchlist,
            AuthRequestContext authContext
    ) {
        this.changeVisibility = Objects.requireNonNull(changeVisibility);
        this.subscribeWatchlist = Objects.requireNonNull(subscribeWatchlist);
        this.unsubscribeWatchlist = Objects.requireNonNull(unsubscribeWatchlist);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
        app.patch("/api/watchlists/{watchlistId}/visibility", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistDtos.VisibilityRequest req = ctx.bodyAsClass(WatchlistDtos.VisibilityRequest.class);
            if (req == null || req.visibility() == null || req.visibility().isBlank()) {
                throw new IllegalArgumentException("Visibility is required");
            }
            WatchlistVisibility visibility = parseVisibility(req.visibility());
            Watchlist updated = changeVisibility.execute(userId, watchlistId, visibility);
            ctx.json(WatchlistDtos.WatchlistResponse.from(
                    WatchlistSummary.from(updated, true, "You")));
        });

        app.post("/api/watchlists/subscribe", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistDtos.SubscribeCodeRequest req = ctx.bodyAsClass(WatchlistDtos.SubscribeCodeRequest.class);
            if (req == null || req.shareCode() == null || req.shareCode().isBlank()) {
                throw new IllegalArgumentException("Share code is required");
            }
            subscribeWatchlist.byShareCode(userId, req.shareCode());
            ctx.status(204);
        });

        app.post("/api/watchlists/{watchlistId}/subscribe", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            subscribeWatchlist.toPublic(userId, watchlistId);
            ctx.status(204);
        });

        app.delete("/api/watchlists/{watchlistId}/subscribe", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            unsubscribeWatchlist.execute(userId, watchlistId);
            ctx.status(204);
        });
    }

    private static WatchlistVisibility parseVisibility(String raw) {
        try {
            return WatchlistVisibility.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid visibility value: " + raw);
        }
    }
}
