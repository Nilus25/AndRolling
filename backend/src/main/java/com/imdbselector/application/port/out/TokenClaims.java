package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public record TokenClaims(UserId userId, int tokenVersion) {
    public TokenClaims {
        Objects.requireNonNull(userId, "userId must not be null");
        if (tokenVersion < 0) {
            throw new IllegalArgumentException("tokenVersion must not be negative");
        }
    }
}
