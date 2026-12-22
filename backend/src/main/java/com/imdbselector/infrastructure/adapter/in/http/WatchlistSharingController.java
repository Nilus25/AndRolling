package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.social.ListWatchlistDirectSharesUseCase;
import com.imdbselector.application.usecase.social.RevokeWatchlistDirectShareUseCase;
import com.imdbselector.application.usecase.social.ShareWatchlistWithFriendUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.infrastructure.adapter.in.http.dto.SocialDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;

public final class WatchlistSharingController {
    private final SubscribeWatchlistUseCase subscribeWatchlist;
    private final UnsubscribeWatchlistUseCase unsubscribeWatchlist;
    private final ListWatchlistDirectSharesUseCase listDirectShares;
    private final ShareWatchlistWithFriendUseCase shareWithFriend;
    private final RevokeWatchlistDirectShareUseCase revokeDirectShare;
    private final AuthRequestContext authContext;

    public WatchlistSharingController(
            SubscribeWatchlistUseCase subscribeWatchlist,
            UnsubscribeWatchlistUseCase unsubscribeWatchlist,
            AuthRequestContext authContext
    ) {
        this(subscribeWatchlist, unsubscribeWatchlist, null, null, null, authContext);
    }

    public WatchlistSharingController(
            SubscribeWatchlistUseCase subscribeWatchlist,
            UnsubscribeWatchlistUseCase unsubscribeWatchlist,
            ListWatchlistDirectSharesUseCase listDirectShares,
            ShareWatchlistWithFriendUseCase shareWithFriend,
            RevokeWatchlistDirectShareUseCase revokeDirectShare,
            AuthRequestContext authContext
    ) {
        this.subscribeWatchlist = Objects.requireNonNull(subscribeWatchlist);
        this.unsubscribeWatchlist = Objects.requireNonNull(unsubscribeWatchlist);
        this.listDirectShares = listDirectShares;
        this.shareWithFriend = shareWithFriend;
        this.revokeDirectShare = revokeDirectShare;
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

        if (listDirectShares != null) {
            app.get("/api/watchlists/{watchlistId}/direct-shares", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                List<SocialDtos.DirectShareRecipientResponse> recipients = listDirectShares
                        .execute(userId, watchlistId)
                        .stream()
                        .map(SocialDtos.DirectShareRecipientResponse::from)
                        .toList();
                ctx.json(recipients);
            });
        }

        if (shareWithFriend != null) {
            app.post("/api/watchlists/{watchlistId}/direct-shares", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                SocialDtos.ShareWatchlistWithFriendRequest req =
                        ctx.bodyAsClass(SocialDtos.ShareWatchlistWithFriendRequest.class);
                if (req == null || req.friendUserId() == null || req.friendUserId().isBlank()) {
                    throw new IllegalArgumentException("friendUserId is required");
                }
                UserId friendId = UserId.fromString(req.friendUserId().trim());
                WatchlistShareRole role = WatchlistShareRole.fromStringOrDefault(req.role(), WatchlistShareRole.VIEWER);
                shareWithFriend.execute(userId, watchlistId, friendId, role);
                ctx.status(204);
            });

            app.patch("/api/watchlists/{watchlistId}/direct-shares/{recipientUserId}", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                UserId recipientId = UserId.fromString(ctx.pathParam("recipientUserId"));
                SocialDtos.UpdateDirectShareRoleRequest req =
                        ctx.bodyAsClass(SocialDtos.UpdateDirectShareRoleRequest.class);
                if (req == null || req.role() == null || req.role().isBlank()) {
                    throw new IllegalArgumentException("role is required");
                }
                WatchlistShareRole role = WatchlistShareRole.fromString(req.role());
                shareWithFriend.updateRole(userId, watchlistId, recipientId, role);
                ctx.status(204);
            });
        }

        if (revokeDirectShare != null) {
            app.delete("/api/watchlists/{watchlistId}/direct-shares/me", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                revokeDirectShare.leaveByRecipient(userId, watchlistId);
                ctx.status(204);
            });

            app.delete("/api/watchlists/{watchlistId}/direct-shares/{recipientUserId}", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                UserId recipientId = UserId.fromString(ctx.pathParam("recipientUserId"));
                revokeDirectShare.revokeByOwner(userId, watchlistId, recipientId);
                ctx.status(204);
            });
        }
    }
}
