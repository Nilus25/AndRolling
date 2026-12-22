package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;

public record WatchlistSummaryProjection(
        WatchlistId id,
        UserId ownerUserId,
        String name,
        WatchlistVisibility visibility,
        String shareCode,
        int itemCount,
        Instant createdAt,
        Instant updatedAt,
        boolean official,
        boolean roomsEnabled,
        LiveWatchlistOperator liveOperator,
        int likeCount
) {
    public WatchlistSummaryProjection {
        likeCount = Math.max(0, likeCount);
    }

    public WatchlistSummaryProjection(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            int itemCount,
            Instant createdAt,
            Instant updatedAt,
            boolean official,
            boolean roomsEnabled,
            LiveWatchlistOperator liveOperator
    ) {
        this(id, ownerUserId, name, visibility, shareCode, itemCount, createdAt, updatedAt, official, roomsEnabled, liveOperator, 0);
    }

    public WatchlistSummaryProjection(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            int itemCount,
            Instant createdAt,
            Instant updatedAt,
            boolean official,
            boolean roomsEnabled
    ) {
        this(id, ownerUserId, name, visibility, shareCode, itemCount, createdAt, updatedAt, official, roomsEnabled, null, 0);
    }

    public WatchlistSummaryProjection(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            int itemCount,
            Instant createdAt,
            Instant updatedAt,
            boolean official
    ) {
        this(id, ownerUserId, name, visibility, shareCode, itemCount, createdAt, updatedAt, official, true, null, 0);
    }

    public WatchlistSummaryProjection(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            int itemCount,
            Instant createdAt,
            Instant updatedAt
    ) {
        this(id, ownerUserId, name, visibility, shareCode, itemCount, createdAt, updatedAt, false, true, null, 0);
    }

    public boolean isLiveLinked() {
        return liveOperator != null;
    }

    public boolean isOwnedBy(UserId userId) {
        return userId != null && ownerUserId != null && ownerUserId.equals(userId);
    }

    public boolean canBeViewedBy(UserId userId, boolean isFriendOfOwner) {
        return canBeViewedBy(userId, isFriendOfOwner, false);
    }

    public boolean canBeViewedBy(UserId userId, boolean isFriendOfOwner, boolean isDirectlyShared) {
        if (isOwnedBy(userId)) {
            return true;
        }
        if (visibility == WatchlistVisibility.PUBLIC) {
            return true;
        }
        if (visibility == WatchlistVisibility.FRIENDS && isFriendOfOwner) {
            return true;
        }
        return isDirectlyShared;
    }
}
