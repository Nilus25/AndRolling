package com.imdbselector.domain.valueobject;

import java.util.Objects;

public final class CatalogText {
    public static final int MAX_PATH_LENGTH = 255;
    public static final int MAX_NAME_LENGTH = 255;

    private CatalogText() {
    }

    public static String trimToNull(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    public static String requireText(String value, int maxLength, String fieldName) {
        return Objects.requireNonNull(trimToNull(value, maxLength), fieldName + " must not be blank");
    }

    public static long requirePositive(long value, String fieldName) {
        if (value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }
}
