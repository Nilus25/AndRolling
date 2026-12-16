package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record WatchlistSuggestionId(UUID value) {
    public WatchlistSuggestionId {
        Objects.requireNonNull(value, "WatchlistSuggestionId must not be null");
    }

    public static WatchlistSuggestionId random() {
        return new WatchlistSuggestionId(UUID.randomUUID());
    }

    public static WatchlistSuggestionId fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("WatchlistSuggestionId must not be blank");
        }
        try {
            return new WatchlistSuggestionId(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid WatchlistSuggestionId: " + raw, ex);
        }
    }
}
