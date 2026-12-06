package com.imdbselector.domain.model;

import java.util.Locale;
import java.util.Set;

public final class CatalogNoiseFilters {
    public static final Set<String> IGNORED_STUDIO_NAMES = Set.of(
            "about:blank"
    );

    private CatalogNoiseFilters() {
    }

    public static boolean isIgnoredStudioName(String name) {
        if (name == null) {
            return true;
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() || IGNORED_STUDIO_NAMES.contains(normalized);
    }
}
