package com.imdbselector.application.usecase.room;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.List;

public record WatchlistRoomView(
        WatchlistId watchlistId,
        String watchlistName,
        String ownerName,
        WatchlistVisibility visibility,
        boolean official,
        boolean owned,
        boolean roomsEnabled,
        boolean canModerate,
        boolean canToggleRoom,
        boolean canContribute,
        int pendingSuggestionCount,
        int totalSuggestions,
        int totalComments,
        List<SuggestionItemView> suggestions,
        List<CommentItemView> comments
) {
    public record SuggestionItemView(
            WatchlistSuggestionId id,
            WatchlistId watchlistId,
            MediaItem media,
            UserId authorUserId,
            String authorName,
            String note,
            SuggestionStatus status,
            int voteCount,
            boolean viewerVoted,
            boolean alreadyInWatchlist,
            boolean canWithdraw,
            boolean canModerate,
            String resolvedByName,
            Instant resolvedAt,
            Instant createdAt
    ) {
    }

    public record CommentItemView(
            WatchlistCommentId id,
            WatchlistId watchlistId,
            UserId authorUserId,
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
    }
}
