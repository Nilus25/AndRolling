package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.room.CreateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.CreateWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.DeleteWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.GetWatchlistRoomUseCase;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.SetWatchlistRoomsEnabledUseCase;
import com.imdbselector.application.usecase.room.ToggleSuggestionVoteUseCase;
import com.imdbselector.application.usecase.room.UpdateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.WithdrawWatchlistSuggestionUseCase;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistRoomController;
import io.javalin.Javalin;

record RoomModule(
        GetWatchlistRoomUseCase getRoom,
        CreateWatchlistSuggestionUseCase createSuggestion,
        ToggleSuggestionVoteUseCase toggleVote,
        ResolveWatchlistSuggestionUseCase resolveSuggestion,
        WithdrawWatchlistSuggestionUseCase withdrawSuggestion,
        CreateWatchlistCommentUseCase createComment,
        UpdateWatchlistCommentUseCase updateComment,
        DeleteWatchlistCommentUseCase deleteComment,
        SetWatchlistRoomsEnabledUseCase setRoomsEnabled
) {
    static RoomModule create(InfrastructureModule infra, CatalogAndSeoModule catalogModule) {
        return new RoomModule(
                new GetWatchlistRoomUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.mediaRepo(),
                        infra.userRepo()
                ),
                new CreateWatchlistSuggestionUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        catalogModule.resolveTmdbMedia(),
                        infra.txManager(),
                        infra.clock()
                ),
                new ToggleSuggestionVoteUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.txManager(),
                        infra.clock()
                ),
                new ResolveWatchlistSuggestionUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.userRepo(),
                        infra.txManager(),
                        infra.clock()
                ),
                new WithdrawWatchlistSuggestionUseCase(
                        infra.watchlistRepo(),
                        infra.roomRepo(),
                        infra.userRepo(),
                        infra.txManager()
                ),
                new CreateWatchlistCommentUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.userRepo(),
                        infra.txManager(),
                        infra.clock()
                ),
                new UpdateWatchlistCommentUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.roomRepo(),
                        infra.userRepo(),
                        infra.txManager(),
                        infra.clock()
                ),
                new DeleteWatchlistCommentUseCase(
                        infra.watchlistRepo(),
                        infra.roomRepo(),
                        infra.userRepo(),
                        infra.txManager()
                ),
                new SetWatchlistRoomsEnabledUseCase(
                        infra.watchlistRepo(),
                        infra.userRepo(),
                        infra.txManager(),
                        infra.clock()
                )
        );
    }

    void registerRoutes(Javalin app, AuthRequestContext authContext, CatalogAndSeoModule catalogModule) {
        new WatchlistRoomController(
                getRoom,
                createSuggestion,
                toggleVote,
                resolveSuggestion,
                withdrawSuggestion,
                createComment,
                updateComment,
                deleteComment,
                setRoomsEnabled,
                authContext,
                catalogModule.scoreSource()
        ).registerRoutes(app);
    }
}
