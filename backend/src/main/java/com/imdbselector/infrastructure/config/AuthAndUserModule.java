package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.CreateReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteUserRatingUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetMediaReviewsUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportLetterboxdArchiveUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.ListUserReviewsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateReviewUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.infrastructure.adapter.in.http.AuthController;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.ReviewController;
import com.imdbselector.infrastructure.adapter.in.http.UserController;
import io.javalin.Javalin;

record AuthAndUserModule(
        RegisterUserUseCase registerUser,
        LoginUserUseCase loginUser,
        LogoutUserUseCase logoutUser,
        AuthenticateTokenUseCase authenticateToken,
        ChangePasswordUseCase changePassword,
        GetUserDetailsUseCase getUserDetails,
        ExportUserDataUseCase exportUserData,
        ImportUserDataUseCase importUserData,
        ImportImdbRatingsUseCase importImdbRatings,
        ImportLetterboxdArchiveUseCase importLetterboxdArchive,
        UpdateQueryFlavorUseCase updateQueryFlavor,
        DeleteUserUseCase deleteUser,
        MarkMediaSeenUseCase markMediaSeen,
        UnmarkMediaSeenUseCase unmarkMediaSeen,
        StartMediaProgressUseCase startMediaProgress,
        ClearMediaProgressUseCase clearMediaProgress,
        UpdateUserPreferencesUseCase updateUserPreferences,
        UpdateUserSubscriptionsUseCase updateUserSubscriptions,
        CreateReviewUseCase createReview,
        UpdateReviewUseCase updateReview,
        DeleteReviewUseCase deleteReview,
        DeleteUserRatingUseCase deleteUserRating,
        GetMediaReviewsUseCase getMediaReviews,
        ListUserReviewsUseCase listUserReviews
) {
    static AuthAndUserModule create(InfrastructureModule infra) {
        DeleteUserUseCase deleteUserUseCase = new DeleteUserUseCase(
                infra.userRepo(),
                infra.watchlistRepo(),
                infra.subscriptionRepo(),
                infra.reviewRepo(),
                infra.friendshipRepo(),
                infra.directShareRepo(),
                infra.roomRepo(),
                infra.communityTagRepo(),
                infra.likeRepo(),
                infra.txManager());

        int maxLetterboxdTmdbLookups = EnvParsers.resolvePositiveInt(
                "LETTERBOXD_MAX_TMDB_LOOKUPS", ImportLetterboxdArchiveUseCase.DEFAULT_MAX_TMDB_LOOKUPS);
        int maxLetterboxdBoxdItLookups = EnvParsers.resolveNonNegativeInt(
                "LETTERBOXD_MAX_BOXDIT_LOOKUPS", ImportLetterboxdArchiveUseCase.DEFAULT_MAX_BOXDIT_LOOKUPS);

        ImportLetterboxdArchiveUseCase importLetterboxdArchiveUseCase = new ImportLetterboxdArchiveUseCase(
                infra.userRepo(),
                infra.mediaRepo(),
                infra.enrichmentRepo(),
                infra.reviewRepo(),
                infra.watchlistRepo(),
                infra.tagRepo(),
                infra.letterboxdArchiveParser(),
                infra.catalogLookup(),
                infra.letterboxdLinkResolver(),
                infra.catalogExecutor(),
                infra.txManager(),
                infra.letterboxdImportJobRegistry(),
                infra.clock(),
                maxLetterboxdTmdbLookups,
                maxLetterboxdBoxdItLookups,
                ImportLetterboxdArchiveUseCase.DEFAULT_TMDB_PER_SECOND,
                ImportLetterboxdArchiveUseCase.DEFAULT_BOXDIT_PER_SECOND
        );

        return new AuthAndUserModule(
                new RegisterUserUseCase(infra.userRepo(), infra.passwordHasher(), infra.tokenPort(), infra.txManager(), infra.clock()),
                new LoginUserUseCase(infra.userRepo(), infra.passwordHasher(), infra.tokenPort()),
                new LogoutUserUseCase(infra.userRepo()),
                new AuthenticateTokenUseCase(infra.tokenPort(), infra.userRepo()),
                new ChangePasswordUseCase(infra.userRepo(), infra.passwordHasher(), infra.tokenPort(), infra.txManager()),
                new GetUserDetailsUseCase(infra.userRepo(), infra.mediaRepo()),
                new ExportUserDataUseCase(
                        infra.userRepo(),
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.mediaRepo(),
                        infra.reviewRepo(),
                        infra.pinRepo(),
                        infra.tagRepo(),
                        infra.tagVoteRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.likeRepo(),
                        infra.clock()),
                new ImportUserDataUseCase(
                        infra.userRepo(),
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.pinRepo(),
                        infra.tagRepo(),
                        infra.reviewRepo(),
                        infra.tagVoteRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.likeRepo(),
                        infra.mediaRepo(),
                        infra.externalCatalogConfigured() ? infra.catalogLookup() : null,
                        infra.txManager(),
                        infra.clock()),
                new ImportImdbRatingsUseCase(
                        infra.userRepo(),
                        infra.mediaRepo(),
                        infra.reviewRepo(),
                        infra.csvParser(),
                        infra.catalogLookup(),
                        infra.enrichmentRepo(),
                        infra.txManager(),
                        infra.clock()),
                importLetterboxdArchiveUseCase,
                new UpdateQueryFlavorUseCase(infra.userRepo(), infra.txManager()),
                deleteUserUseCase,
                new MarkMediaSeenUseCase(infra.userRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new UnmarkMediaSeenUseCase(infra.userRepo(), infra.txManager()),
                new StartMediaProgressUseCase(infra.userRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new ClearMediaProgressUseCase(infra.userRepo(), infra.txManager()),
                new UpdateUserPreferencesUseCase(infra.userRepo()),
                new UpdateUserSubscriptionsUseCase(infra.userRepo()),
                new CreateReviewUseCase(infra.reviewRepo(), infra.userRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new UpdateReviewUseCase(infra.reviewRepo(), infra.txManager(), infra.clock()),
                new DeleteReviewUseCase(infra.reviewRepo(), infra.txManager(), infra.clock()),
                new DeleteUserRatingUseCase(infra.reviewRepo(), infra.txManager()),
                new GetMediaReviewsUseCase(infra.reviewRepo(), infra.mediaRepo()),
                new ListUserReviewsUseCase(infra.reviewRepo())
        );
    }

    void registerRoutes(
            Javalin app,
            AuthRequestContext authContext,
            SecuritySettings settings,
            java.time.Clock clock
    ) {
        new AuthController(
                registerUser,
                loginUser,
                logoutUser,
                changePassword,
                getUserDetails,
                authContext
        ).registerRoutes(app);
        new UserController(
                exportUserData,
                importUserData,
                importImdbRatings,
                importLetterboxdArchive,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                updateUserPreferences,
                updateUserSubscriptions,
                authContext,
                clock,
                settings.maxUploadBytes(),
                UserController.DEFAULT_MAX_LETTERBOXD_ZIP_BYTES
        ).registerRoutes(app);
        new ReviewController(
                createReview,
                updateReview,
                deleteReview,
                deleteUserRating,
                getMediaReviews,
                listUserReviews,
                authContext
        ).registerRoutes(app);
    }
}
