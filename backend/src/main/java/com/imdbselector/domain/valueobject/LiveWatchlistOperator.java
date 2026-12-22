package com.imdbselector.domain.valueobject;

import java.util.Locale;
import java.util.Optional;

public enum LiveWatchlistOperator {
    UNION,
    INTERSECTION,
    DIFFERENCE;

    public static final int MAX_SOURCES = 5;

    public int minSources() {
        return 2;
    }

    public int maxSources() {
        return this == DIFFERENCE ? 2 : MAX_SOURCES;
    }

    public static LiveWatchlistOperator fromString(String raw) {
        return tryFromString(raw)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid live watchlist operator: " + raw));
    }

    public static Optional<LiveWatchlistOperator> tryFromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (LiveWatchlistOperator candidate : values()) {
            if (candidate.name().equals(normalized)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
