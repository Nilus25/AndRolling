package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Objects;

public record DirectWatchlistShare(
        WatchlistId watchlistId,
        UserId recipientUserId,
        UserId sharedByUserId,
        Instant sharedAt
) {
    public DirectWatchlistShare {
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(recipientUserId, "recipientUserId must not be null");
        Objects.requireNonNull(sharedByUserId, "sharedByUserId must not be null");
        Objects.requireNonNull(sharedAt, "sharedAt must not be null");
        if (recipientUserId.equals(sharedByUserId)) {
            throw new IllegalArgumentException("Cannot directly share a watchlist with yourself");
        }
    }
}
