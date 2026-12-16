package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.room.CreateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.CreateWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.DeleteWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.GetWatchlistRoomUseCase;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.SetWatchlistRoomsEnabledUseCase;
import com.imdbselector.application.usecase.room.ToggleSuggestionVoteUseCase;
import com.imdbselector.application.usecase.room.UpdateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.WatchlistRoomView;
import com.imdbselector.application.usecase.room.WithdrawWatchlistSuggestionUseCase;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistRoomDtos;
import io.javalin.Javalin;

import java.util.Map;
import java.util.Objects;

public final class WatchlistRoomController {
    private final GetWatchlistRoomUseCase getRoom;
    private final CreateWatchlistSuggestionUseCase createSuggestion;
    private final ToggleSuggestionVoteUseCase toggleVote;
    private final ResolveWatchlistSuggestionUseCase resolveSuggestion;
    private final WithdrawWatchlistSuggestionUseCase withdrawSuggestion;
    private final CreateWatchlistCommentUseCase createComment;
    private final UpdateWatchlistCommentUseCase updateComment;
    private final DeleteWatchlistCommentUseCase deleteComment;
    private final SetWatchlistRoomsEnabledUseCase setRoomsEnabled;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSource;

    public WatchlistRoomController(
            GetWatchlistRoomUseCase getRoom,
            CreateWatchlistSuggestionUseCase createSuggestion,
            ToggleSuggestionVoteUseCase toggleVote,
            ResolveWatchlistSuggestionUseCase resolveSuggestion,
            WithdrawWatchlistSuggestionUseCase withdrawSuggestion,
            CreateWatchlistCommentUseCase createComment,
            UpdateWatchlistCommentUseCase updateComment,
            DeleteWatchlistCommentUseCase deleteComment,
            SetWatchlistRoomsEnabledUseCase setRoomsEnabled,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSource
    ) {
        this.getRoom = Objects.requireNonNull(getRoom);
        this.createSuggestion = Objects.requireNonNull(createSuggestion);
        this.toggleVote = Objects.requireNonNull(toggleVote);
        this.resolveSuggestion = Objects.requireNonNull(resolveSuggestion);
        this.withdrawSuggestion = Objects.requireNonNull(withdrawSuggestion);
        this.createComment = Objects.requireNonNull(createComment);
        this.updateComment = Objects.requireNonNull(updateComment);
        this.deleteComment = Objects.requireNonNull(deleteComment);
        this.setRoomsEnabled = Objects.requireNonNull(setRoomsEnabled);
        this.authContext = Objects.requireNonNull(authContext);
        this.scoreSource = scoreSource == null ? ScoreSourcePreference.OMDB : scoreSource;
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/watchlists/{watchlistId}/room", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            String rawStatus = ctx.queryParam("status");
            SuggestionStatus statusFilter = parseStatusFilter(rawStatus);
            int suggestionsLimit = parseIntOrDefault(
                    "suggestionsLimit", ctx.queryParam("suggestionsLimit"), GetWatchlistRoomUseCase.DEFAULT_SUGGESTIONS_LIMIT);
            int suggestionsOffset = parseIntOrDefault("suggestionsOffset", ctx.queryParam("suggestionsOffset"), 0);
            int commentsLimit = parseIntOrDefault(
                    "commentsLimit", ctx.queryParam("commentsLimit"), GetWatchlistRoomUseCase.DEFAULT_COMMENTS_LIMIT);
            int commentsOffset = parseIntOrDefault("commentsOffset", ctx.queryParam("commentsOffset"), 0);

            WatchlistRoomView view = getRoom.execute(
                    actorId,
                    watchlistId,
                    statusFilter,
                    suggestionsLimit,
                    suggestionsOffset,
                    commentsLimit,
                    commentsOffset
            );
            ctx.json(WatchlistRoomDtos.WatchlistRoomResponse.from(view, scoreSource));
        });

        app.patch("/api/watchlists/{watchlistId}/room/settings", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistRoomDtos.ToggleRoomRequest req = ctx.bodyAsClass(WatchlistRoomDtos.ToggleRoomRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            Watchlist updated = setRoomsEnabled.execute(actorId, watchlistId, req.roomsEnabled());
            ctx.json(Map.of("watchlistId", updated.id().value(), "roomsEnabled", updated.roomsEnabled()));
        });

        app.post("/api/watchlists/{watchlistId}/room/suggestions", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistRoomDtos.CreateSuggestionRequest req =
                    ctx.bodyAsClass(WatchlistRoomDtos.CreateSuggestionRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            MediaId mediaId = (req.mediaId() == null || req.mediaId().isBlank())
                    ? null
                    : MediaId.fromString(req.mediaId());
            MediaType mediaType = (req.mediaType() == null || req.mediaType().isBlank())
                    ? null
                    : MediaType.fromLabel(req.mediaType());
            WatchlistRoomView.SuggestionItemView created = createSuggestion.execute(
                    actorId,
                    watchlistId,
                    mediaId,
                    req.tmdbId(),
                    mediaType,
                    req.note()
            );
            ctx.status(201).json(WatchlistRoomDtos.SuggestionItemResponse.from(created, scoreSource));
        });

        app.post("/api/watchlists/{watchlistId}/room/suggestions/{suggestionId}/vote", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistSuggestionId suggestionId = WatchlistSuggestionId.fromString(ctx.pathParam("suggestionId"));
            WatchlistRoomRepository.VoteToggleResult result = toggleVote.execute(actorId, watchlistId, suggestionId);
            ctx.json(WatchlistRoomDtos.VoteToggleResponse.from(result));
        });

        app.patch("/api/watchlists/{watchlistId}/room/suggestions/{suggestionId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistSuggestionId suggestionId = WatchlistSuggestionId.fromString(ctx.pathParam("suggestionId"));
            WatchlistRoomDtos.ResolveSuggestionRequest req =
                    ctx.bodyAsClass(WatchlistRoomDtos.ResolveSuggestionRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            ResolveWatchlistSuggestionUseCase.Action action =
                    ResolveWatchlistSuggestionUseCase.Action.fromString(req.action());
            boolean removeItemOnReopen = Boolean.TRUE.equals(req.removeItemOnReopen());
            ResolveWatchlistSuggestionUseCase.ResolutionResult result =
                    resolveSuggestion.execute(actorId, watchlistId, suggestionId, action, removeItemOnReopen);
            ctx.json(WatchlistRoomDtos.ResolveSuggestionResponse.from(result));
        });

        app.delete("/api/watchlists/{watchlistId}/room/suggestions/{suggestionId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistSuggestionId suggestionId = WatchlistSuggestionId.fromString(ctx.pathParam("suggestionId"));
            withdrawSuggestion.execute(actorId, watchlistId, suggestionId);
            ctx.status(204);
        });

        app.post("/api/watchlists/{watchlistId}/room/comments", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistRoomDtos.UpsertCommentRequest req =
                    ctx.bodyAsClass(WatchlistRoomDtos.UpsertCommentRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            WatchlistRoomView.CommentItemView created = createComment.execute(actorId, watchlistId, req.body());
            ctx.status(201).json(WatchlistRoomDtos.CommentItemResponse.from(created));
        });

        app.patch("/api/watchlists/{watchlistId}/room/comments/{commentId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistCommentId commentId = WatchlistCommentId.fromString(ctx.pathParam("commentId"));
            WatchlistRoomDtos.UpsertCommentRequest req =
                    ctx.bodyAsClass(WatchlistRoomDtos.UpsertCommentRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            WatchlistRoomView.CommentItemView updated =
                    updateComment.execute(actorId, watchlistId, commentId, req.body());
            ctx.json(WatchlistRoomDtos.CommentItemResponse.from(updated));
        });

        app.delete("/api/watchlists/{watchlistId}/room/comments/{commentId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistCommentId commentId = WatchlistCommentId.fromString(ctx.pathParam("commentId"));
            deleteComment.execute(actorId, watchlistId, commentId);
            ctx.status(204);
        });
    }

    private static SuggestionStatus parseStatusFilter(String raw) {
        if (raw == null || raw.isBlank() || "PENDING".equalsIgnoreCase(raw.trim())) {
            return SuggestionStatus.PENDING;
        }
        if ("ALL".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return SuggestionStatus.fromString(raw);
    }

    private static int parseIntOrDefault(String name, String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid integer for '" + name + "': " + raw);
        }
    }
}
