package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum WatchlistShareRole {
    VIEWER,
    EDITOR;

    public boolean canEdit() {
        return this == EDITOR;
    }

    public static WatchlistShareRole fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Share role must not be blank");
        }
        try {
            return WatchlistShareRole.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported watchlist share role: " + raw, ex);
        }
    }

    public static WatchlistShareRole fromStringOrDefault(String raw, WatchlistShareRole fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return fromString(raw);
    }
}
