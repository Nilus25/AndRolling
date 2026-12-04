package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum ScoreSourcePreference {
    OMDB,
    TMDB,
    ANDROLLING;

    public static ScoreSourcePreference fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("scoreSource must not be blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "OMDB" -> OMDB;
            case "TMDB" -> TMDB;
            case "ANDROLLING" -> ANDROLLING;
            default -> throw new IllegalArgumentException("Unsupported scoreSource value: " + raw);
        };
    }
}
