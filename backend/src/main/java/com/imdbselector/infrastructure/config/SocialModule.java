package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.social.GetSocialOverviewUseCase;
import com.imdbselector.application.usecase.social.GetWatchlistCreatorReviewUseCase;
import com.imdbselector.application.usecase.social.ListWatchlistDirectSharesUseCase;
import com.imdbselector.application.usecase.social.RegenerateFriendCodeUseCase;
import com.imdbselector.application.usecase.social.RemoveFriendshipUseCase;
import com.imdbselector.application.usecase.social.RespondFriendRequestUseCase;
import com.imdbselector.application.usecase.social.RevokeWatchlistDirectShareUseCase;
import com.imdbselector.application.usecase.social.SendFriendRequestUseCase;
import com.imdbselector.application.usecase.social.ShareWatchlistWithFriendUseCase;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.SocialController;
import io.javalin.Javalin;

record SocialModule(
        GetSocialOverviewUseCase getSocialOverview,
        SendFriendRequestUseCase sendFriendRequest,
        RespondFriendRequestUseCase respondFriendRequest,
        RemoveFriendshipUseCase removeFriendship,
        RegenerateFriendCodeUseCase regenerateFriendCode,
        ListWatchlistDirectSharesUseCase listDirectShares,
        ShareWatchlistWithFriendUseCase shareWithFriend,
        RevokeWatchlistDirectShareUseCase revokeDirectShare,
        GetWatchlistCreatorReviewUseCase getWatchlistCreatorReview
) {
    static SocialModule create(InfrastructureModule infra) {
        return new SocialModule(
                new GetSocialOverviewUseCase(infra.userRepo(), infra.friendshipRepo(), infra.txManager()),
                new SendFriendRequestUseCase(infra.userRepo(), infra.friendshipRepo(), infra.txManager(), infra.clock()),
                new RespondFriendRequestUseCase(infra.friendshipRepo(), infra.userRepo(), infra.txManager(), infra.clock()),
                new RemoveFriendshipUseCase(
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.watchlistRepo(),
                        infra.pinRepo(),
                        infra.subscriptionRepo(),
                        infra.txManager()),
                new RegenerateFriendCodeUseCase(infra.userRepo(), infra.txManager()),
                new ListWatchlistDirectSharesUseCase(infra.watchlistRepo(), infra.directShareRepo(), infra.userRepo()),
                new ShareWatchlistWithFriendUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.txManager(),
                        infra.clock()),
                new RevokeWatchlistDirectShareUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.pinRepo(),
                        infra.txManager()),
                new GetWatchlistCreatorReviewUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.reviewRepo(),
                        infra.userRepo())
        );
    }

    void registerRoutes(Javalin app, AuthRequestContext authContext) {
        new SocialController(
                getSocialOverview,
                sendFriendRequest,
                respondFriendRequest,
                removeFriendship,
                regenerateFriendCode,
                authContext
        ).registerRoutes(app);
    }
}
