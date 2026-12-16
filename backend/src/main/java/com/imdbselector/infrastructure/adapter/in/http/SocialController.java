package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.social.FriendSummary;
import com.imdbselector.application.usecase.social.GetSocialOverviewUseCase;
import com.imdbselector.application.usecase.social.RegenerateFriendCodeUseCase;
import com.imdbselector.application.usecase.social.RemoveFriendshipUseCase;
import com.imdbselector.application.usecase.social.RespondFriendRequestUseCase;
import com.imdbselector.application.usecase.social.SendFriendRequestUseCase;
import com.imdbselector.application.usecase.social.SocialOverview;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.SocialDtos;
import io.javalin.Javalin;

import java.util.Objects;

public final class SocialController {
    private final GetSocialOverviewUseCase getSocialOverview;
    private final SendFriendRequestUseCase sendFriendRequest;
    private final RespondFriendRequestUseCase respondFriendRequest;
    private final RemoveFriendshipUseCase removeFriendship;
    private final RegenerateFriendCodeUseCase regenerateFriendCode;
    private final AuthRequestContext authContext;

    public SocialController(
            GetSocialOverviewUseCase getSocialOverview,
            SendFriendRequestUseCase sendFriendRequest,
            RespondFriendRequestUseCase respondFriendRequest,
            RemoveFriendshipUseCase removeFriendship,
            RegenerateFriendCodeUseCase regenerateFriendCode,
            AuthRequestContext authContext
    ) {
        this.getSocialOverview = Objects.requireNonNull(getSocialOverview);
        this.sendFriendRequest = Objects.requireNonNull(sendFriendRequest);
        this.respondFriendRequest = Objects.requireNonNull(respondFriendRequest);
        this.removeFriendship = Objects.requireNonNull(removeFriendship);
        this.regenerateFriendCode = Objects.requireNonNull(regenerateFriendCode);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/friends", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            SocialOverview overview = getSocialOverview.execute(userId);
            ctx.json(SocialDtos.SocialOverviewResponse.from(overview));
        });

        app.post("/api/friends/requests", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            SocialDtos.SendFriendRequestPayload body = ctx.bodyAsClass(SocialDtos.SendFriendRequestPayload.class);
            if (body == null || body.identifier() == null || body.identifier().isBlank()) {
                throw new IllegalArgumentException("Username or friend code is required");
            }
            SendFriendRequestUseCase.Result result = sendFriendRequest.execute(userId, body.identifier());
            ctx.status(201).json(SocialDtos.SendFriendRequestResponse.from(result));
        });

        app.post("/api/friends/requests/{requesterUserId}/accept", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserId requesterId = UserId.fromString(ctx.pathParam("requesterUserId"));
            FriendSummary friend = respondFriendRequest.accept(userId, requesterId);
            ctx.json(SocialDtos.FriendSummaryResponse.from(friend));
        });

        app.post("/api/friends/requests/{requesterUserId}/decline", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserId requesterId = UserId.fromString(ctx.pathParam("requesterUserId"));
            respondFriendRequest.decline(userId, requesterId);
            ctx.status(204);
        });

        app.delete("/api/friends/{otherUserId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserId otherId = UserId.fromString(ctx.pathParam("otherUserId"));
            removeFriendship.execute(userId, otherId);
            ctx.status(204);
        });

        app.post("/api/friends/code/regenerate", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            FriendCode nextCode = regenerateFriendCode.execute(userId);
            ctx.json(SocialDtos.FriendCodeResponse.from(nextCode));
        });
    }
}
