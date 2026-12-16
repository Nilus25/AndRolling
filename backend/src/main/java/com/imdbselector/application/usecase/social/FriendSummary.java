package com.imdbselector.application.usecase.social;

import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;

public record FriendSummary(
        UserId userId,
        String username,
        Instant since
) {
}
