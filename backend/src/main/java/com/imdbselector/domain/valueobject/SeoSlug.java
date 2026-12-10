package com.imdbselector.domain.valueobject;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public final class SeoSlug {
    private static final int MAX_SLUG_LENGTH = 80;
    private static final int UUID_LENGTH = 36;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private SeoSlug() {
    }

    public static String slugifyTitle(String title, ReleaseYear releaseYear) {
        String base = slugifyText(title, "title");
        if (releaseYear == null) {
            return base;
        }
        String yearSuffix = "-" + releaseYear.value();
        if (base.endsWith(yearSuffix)) {
            return base;
        }
        return base + yearSuffix;
    }

    public static String slugifyWatchlist(String name) {
        return slugifyText(name, "watchlist");
    }

    public static String titleSegment(MediaId id, String title, ReleaseYear releaseYear) {
        Objects.requireNonNull(id, "id must not be null");
        return slugifyTitle(title, releaseYear) + "-" + id.value();
    }

    public static String watchlistSegment(WatchlistId id, String name) {
        Objects.requireNonNull(id, "id must not be null");
        return slugifyWatchlist(name) + "-" + id.value();
    }

    public static Optional<MediaId> parseMediaId(String slugOrId) {
        return extractUuidSuffix(slugOrId).map(MediaId::new);
    }

    public static Optional<WatchlistId> parseWatchlistId(String slugOrId) {
        return extractUuidSuffix(slugOrId).map(WatchlistId::new);
    }

    public static Optional<UUID> extractUuidSuffix(String slugOrId) {
        if (slugOrId == null || slugOrId.isBlank()) {
            return Optional.empty();
        }
        String trimmed = slugOrId.trim();
        if (trimmed.length() == UUID_LENGTH) {
            return tryParseUuid(trimmed);
        }
        if (trimmed.length() > UUID_LENGTH + 1 && trimmed.charAt(trimmed.length() - UUID_LENGTH - 1) == '-') {
            return tryParseUuid(trimmed.substring(trimmed.length() - UUID_LENGTH));
        }
        return Optional.empty();
    }

    private static Optional<UUID> tryParseUuid(String candidate) {
        try {
            return Optional.of(UUID.fromString(candidate));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static String slugifyText(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(normalized).replaceAll("");
        String lower = stripped.toLowerCase(Locale.ROOT);
        String dashed = NON_ALPHANUMERIC.matcher(lower).replaceAll("-");
        String trimmedDashes = trimDashes(dashed);
        if (trimmedDashes.length() > MAX_SLUG_LENGTH) {
            trimmedDashes = trimDashes(trimmedDashes.substring(0, MAX_SLUG_LENGTH));
        }
        return trimmedDashes.isEmpty() ? fallback : trimmedDashes;
    }

    private static String trimDashes(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '-') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '-') {
            end--;
        }
        return value.substring(start, end);
    }
}
