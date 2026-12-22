package com.imdbselector.application.usecase.social;

import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.time.Instant;
import java.util.Objects;

public record DirectShareRecipient(
        UserId userId,
        String username,
        WatchlistShareRole role,
        Instant sharedAt
) {
    public DirectShareRecipient {
        role = Objects.requireNonNullElse(role, WatchlistShareRole.VIEWER);
    }

    public DirectShareRecipient(UserId userId, String username, Instant sharedAt) {
        this(userId, username, WatchlistShareRole.VIEWER, sharedAt);
    }
}
