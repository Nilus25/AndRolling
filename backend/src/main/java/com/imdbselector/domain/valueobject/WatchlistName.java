package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.regex.Pattern;

public record WatchlistName(String value) {
    public static final int MAX_LENGTH = 100;
    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}");

    public WatchlistName {
        Objects.requireNonNull(value, "Watchlist name must not be null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Watchlist name must not be blank");
        }
        if (trimmed.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Watchlist name must be at most " + MAX_LENGTH + " characters");
        }
        if (CONTROL_CHARS.matcher(trimmed).find()) {
            throw new IllegalArgumentException("Watchlist name must not contain control characters");
        }
        value = trimmed;
    }

    public static WatchlistName of(String raw) {
        return new WatchlistName(raw);
    }
}
