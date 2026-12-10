package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record ReviewText(String value) {
    public static final int MAX_LENGTH = 10_000;

    public ReviewText {
        Objects.requireNonNull(value, "ReviewText must not be null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("ReviewText must not be blank");
        }
        if (trimmed.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("ReviewText exceeds max length " + MAX_LENGTH);
        }
        value = trimmed;
    }

    public static ReviewText ofNullable(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return new ReviewText(trimmed);
    }
}
