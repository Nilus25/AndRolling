package com.imdbselector.domain.valueobject;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record TagSlug(String value) {
    public static final int MAX_LENGTH = 64;
    private static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9-]{1,64}$");

    public TagSlug {
        Objects.requireNonNull(value, "Tag slug must not be null");
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!VALID_SLUG.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid tag slug: " + value);
        }
        value = normalized;
    }

    public static TagSlug of(String raw) {
        return new TagSlug(raw);
    }
}
