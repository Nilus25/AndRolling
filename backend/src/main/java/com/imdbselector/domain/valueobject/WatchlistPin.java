package com.imdbselector.domain.valueobject;

import java.time.Instant;
import java.util.Objects;

public record WatchlistPin(UserId userId, WatchlistId watchlistId, Instant pinnedAt) {
    public WatchlistPin {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(pinnedAt, "pinnedAt must not be null");
    }
}
