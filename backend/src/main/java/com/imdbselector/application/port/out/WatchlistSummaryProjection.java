package com.imdbselector.application.port.out;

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
        boolean official
) {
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
        this(id, ownerUserId, name, visibility, shareCode, itemCount, createdAt, updatedAt, false);
    }
    public boolean isOwnedBy(UserId userId) {
        return userId != null && ownerUserId != null && ownerUserId.equals(userId);
    }

    public boolean canBeViewedBy(UserId userId, boolean isSubscribed) {
        if (isOwnedBy(userId)) {
            return true;
        }
        if (visibility == WatchlistVisibility.PUBLIC) {
            return true;
        }
        return visibility == WatchlistVisibility.SHARED && isSubscribed;
    }
}
