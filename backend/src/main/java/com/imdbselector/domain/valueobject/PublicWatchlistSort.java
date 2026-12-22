package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum PublicWatchlistSort {
    MOST_LIKED,
    MOST_FOLLOWED,
    NEWEST;

    public static PublicWatchlistSort fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return MOST_LIKED;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (PublicWatchlistSort candidate : values()) {
            if (candidate.name().equals(normalized)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unsupported public watchlist sort: " + raw);
    }
}
