package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record WatchlistCommentId(UUID value) {
    public WatchlistCommentId {
        Objects.requireNonNull(value, "WatchlistCommentId must not be null");
    }

    public static WatchlistCommentId random() {
        return new WatchlistCommentId(UUID.randomUUID());
    }

    public static WatchlistCommentId fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("WatchlistCommentId must not be blank");
        }
        try {
            return new WatchlistCommentId(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid WatchlistCommentId: " + raw, ex);
        }
    }
}
