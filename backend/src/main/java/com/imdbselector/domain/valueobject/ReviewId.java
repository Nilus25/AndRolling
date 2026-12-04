package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record ReviewId(UUID value) {
    public ReviewId {
        Objects.requireNonNull(value, "ReviewId must not be null");
    }

    public static ReviewId random() {
        return new ReviewId(UUID.randomUUID());
    }

    public static ReviewId of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("ReviewId must not be blank");
        }
        return new ReviewId(UUID.fromString(raw.trim()));
    }
}
