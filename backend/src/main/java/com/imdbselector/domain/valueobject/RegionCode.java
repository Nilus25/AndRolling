package com.imdbselector.domain.valueobject;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record RegionCode(String value) {
    private static final Pattern ISO_ALPHA_2 = Pattern.compile("^[A-Z]{2}$");

    public RegionCode {
        Objects.requireNonNull(value, "Region code must not be null");
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ISO_ALPHA_2.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Region code must be two ISO 3166-1 letters: " + value);
        }
        value = normalized;
    }

    public static RegionCode of(String raw) {
        return new RegionCode(raw);
    }

    public static boolean isValid(String raw) {
        return raw != null && ISO_ALPHA_2.matcher(raw.trim().toUpperCase(Locale.ROOT)).matches();
    }
}
