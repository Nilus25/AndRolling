package com.imdbselector.domain.valueobject;

import java.util.Arrays;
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
        return Arrays.stream(values())
                .filter(t -> t.label.equalsIgnoreCase(normalized) || t.name().equalsIgnoreCase(normalized))
                .findFirst();
    }

    public static MediaType fromLabel(String raw) {
        return tryFromLabel(raw)
                .orElseThrow(() -> new IllegalArgumentException("Unsupported media type: " + raw));
    }
}
