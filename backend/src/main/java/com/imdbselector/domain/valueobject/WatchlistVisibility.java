package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum WatchlistVisibility {
    PRIVATE,
    FRIENDS,
    PUBLIC;

    public static WatchlistVisibility fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Visibility must not be blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (WatchlistVisibility value : values()) {
            if (value.name().equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Invalid watchlist visibility: " + raw);
    }
}
