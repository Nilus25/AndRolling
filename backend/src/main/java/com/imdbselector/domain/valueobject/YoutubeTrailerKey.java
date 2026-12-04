package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.regex.Pattern;

public record YoutubeTrailerKey(String value) {
    public static final int MAX_LENGTH = 32;
    private static final Pattern VALID_KEY = Pattern.compile("^[A-Za-z0-9_-]{6,32}$");

    public YoutubeTrailerKey {
        Objects.requireNonNull(value, "YouTube trailer key must not be null");
        String trimmed = value.trim();
        if (!VALID_KEY.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid YouTube trailer key");
        }
        value = trimmed;
    }

    public static YoutubeTrailerKey ofNullable(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return VALID_KEY.matcher(trimmed).matches() ? new YoutubeTrailerKey(trimmed) : null;
    }
}
