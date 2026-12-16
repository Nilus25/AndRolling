package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.WatchlistRoomView;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WatchlistRoomDtos {
    private WatchlistRoomDtos() {
    }

    public record CreateSuggestionRequest(
            String mediaId,
            Long tmdbId,
            String mediaType,
            String note
    ) {
    }

    public record ResolveSuggestionRequest(
            String action,
            Boolean removeItemOnReopen
    ) {
    }

    public record UpsertCommentRequest(String body) {
    }

    public record ToggleRoomRequest(boolean roomsEnabled) {
    }

    public record VoteToggleResponse(boolean voted, int voteCount) {
        public static VoteToggleResponse from(WatchlistRoomRepository.VoteToggleResult result) {
            return new VoteToggleResponse(result.voted(), result.voteCount());
        }
    }

    public record ResolveSuggestionResponse(
            UUID suggestionId,
            String status,
            boolean addedToWatchlist,
            boolean removedFromWatchlist,
            Instant resolvedAt
    ) {
        public static ResolveSuggestionResponse from(ResolveWatchlistSuggestionUseCase.ResolutionResult result) {
            return new ResolveSuggestionResponse(
                    result.suggestion().id().value(),
                    result.suggestion().status().name(),
                    result.addedToWatchlist(),
                    result.removedFromWatchlist(),
                    result.suggestion().resolvedAt()
            );
        }
    }

    public record SuggestionItemResponse(
            UUID id,
            UUID watchlistId,
            MediaItemResponse media,
            UUID authorUserId,
            String authorName,
            String note,
            String status,
            int voteCount,
            boolean viewerVoted,
            boolean alreadyInWatchlist,
            boolean canWithdraw,
            boolean canModerate,
            String resolvedByName,
            Instant resolvedAt,
            Instant createdAt
    ) {
        public static SuggestionItemResponse from(
                WatchlistRoomView.SuggestionItemView view,
                ScoreSourcePreference scoreSource
        ) {
            return new SuggestionItemResponse(
                    view.id().value(),
                    view.watchlistId().value(),
                    MediaItemResponse.from(view.media(), scoreSource, null, null),
                    view.authorUserId().value(),
                    view.authorName(),
                    view.note(),
                    view.status().name(),
                    view.voteCount(),
                    view.viewerVoted(),
                    view.alreadyInWatchlist(),
                    view.canWithdraw(),
                    view.canModerate(),
                    view.resolvedByName(),
                    view.resolvedAt(),
                    view.createdAt()
            );
        }
    }

    public record CommentItemResponse(
            UUID id,
            UUID watchlistId,
            UUID authorUserId,
            String authorName,
            boolean authorIsOwner,
            boolean authorIsAdmin,
            String body,
            boolean edited,
            boolean canEdit,
            boolean canDelete,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static CommentItemResponse from(WatchlistRoomView.CommentItemView view) {
            return new CommentItemResponse(
                    view.id().value(),
                    view.watchlistId().value(),
                    view.authorUserId().value(),
                    view.authorName(),
                    view.authorIsOwner(),
                    view.authorIsAdmin(),
                    view.body(),
                    view.edited(),
                    view.canEdit(),
                    view.canDelete(),
                    view.createdAt(),
                    view.updatedAt()
            );
        }
    }

    public record WatchlistRoomResponse(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            String visibility,
            boolean official,
            boolean owned,
            boolean roomsEnabled,
            boolean canModerate,
            boolean canToggleRoom,
            boolean canContribute,
            int pendingSuggestionCount,
            int totalSuggestions,
            int totalComments,
            List<SuggestionItemResponse> suggestions,
            List<CommentItemResponse> comments
    ) {
        public static WatchlistRoomResponse from(
                WatchlistRoomView view,
                ScoreSourcePreference scoreSource
        ) {
            return new WatchlistRoomResponse(
                    view.watchlistId().value(),
                    view.watchlistName(),
                    view.ownerName(),
                    view.visibility().name(),
                    view.official(),
                    view.owned(),
                    view.roomsEnabled(),
                    view.canModerate(),
                    view.canToggleRoom(),
                    view.canContribute(),
                    view.pendingSuggestionCount(),
                    view.totalSuggestions(),
                    view.totalComments(),
                    view.suggestions().stream().map(s -> SuggestionItemResponse.from(s, scoreSource)).toList(),
                    view.comments().stream().map(CommentItemResponse::from).toList()
            );
        }
    }
}
