package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.Objects;

public final class WatchlistSharingController {
    private final SubscribeWatchlistUseCase subscribeWatchlist;
    private final UnsubscribeWatchlistUseCase unsubscribeWatchlist;
    private final AuthRequestContext authContext;

    public WatchlistSharingController(
            SubscribeWatchlistUseCase subscribeWatchlist,
            UnsubscribeWatchlistUseCase unsubscribeWatchlist,
            AuthRequestContext authContext
    ) {
        this.subscribeWatchlist = Objects.requireNonNull(subscribeWatchlist);
        this.unsubscribeWatchlist = Objects.requireNonNull(unsubscribeWatchlist);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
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
}
