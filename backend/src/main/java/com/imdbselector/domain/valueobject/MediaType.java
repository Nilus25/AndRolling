package com.imdbselector.domain.valueobject;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum MediaType {
    MOVIE("Movie"),
    TV_SERIES("TV Series"),
    TV_MOVIE("TV Movie"),
    SHORT("Short"),
    TV_MINI_SERIES("TV Mini Series");

    private final String label;

    MediaType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isEpisodic() {
        return this == TV_SERIES || this == TV_MINI_SERIES;
    }

    public static Optional<MediaType> tryFromLabel(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim();
        Optional<MediaType> direct = Arrays.stream(values())
                .filter(t -> t.label.equalsIgnoreCase(normalized) || t.name().equalsIgnoreCase(normalized))
                .findFirst();
        if (direct.isPresent()) {
            return direct;
        }
        String compact = normalized.toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
        return switch (compact) {
            case "movie", "feature", "featurefilm" -> Optional.of(MOVIE);
            case "tvseries", "series" -> Optional.of(TV_SERIES);
            case "tvminiseries", "miniseries" -> Optional.of(TV_MINI_SERIES);
            case "tvmovie", "tvspecial" -> Optional.of(TV_MOVIE);
            case "short", "tvshort", "shortfilm" -> Optional.of(SHORT);
            default -> Optional.empty();
        };
    }

    public static MediaType fromLabel(String raw) {
        return tryFromLabel(raw)
                .orElseThrow(() -> new IllegalArgumentException("Unsupported media type: " + raw));
    }
}
