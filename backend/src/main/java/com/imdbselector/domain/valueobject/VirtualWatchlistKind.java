package com.imdbselector.domain.valueobject;

import java.util.Locale;
import java.util.Optional;

public enum VirtualWatchlistKind {
    SEEN("virtual:seen", "Watched"),
    IN_PROGRESS("virtual:in-progress", "In progress"),
    REVIEWED("virtual:reviewed", "Reviewed");

    private final String slug;
    private final String defaultDisplayName;

    VirtualWatchlistKind(String slug, String defaultDisplayName) {
        this.slug = slug;
        this.defaultDisplayName = defaultDisplayName;
    }

    public String slug() {
        return slug;
    }

    public String defaultDisplayName() {
        return defaultDisplayName;
    }

    public static Optional<VirtualWatchlistKind> tryParse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        for (VirtualWatchlistKind kind : values()) {
            if (kind.slug.equalsIgnoreCase(trimmed)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    public static Optional<VirtualWatchlistKind> tryParseQuerySlug(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "virtual:seen", "seen", "watched" -> Optional.of(SEEN);
            case "virtual:in-progress", "in-progress", "in_progress", "in progress", "started" ->
                    Optional.of(IN_PROGRESS);
            case "virtual:reviewed", "reviewed" -> Optional.of(REVIEWED);
            default -> Optional.empty();
        };
    }
}
