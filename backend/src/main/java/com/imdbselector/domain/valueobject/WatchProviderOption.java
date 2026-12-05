package com.imdbselector.domain.valueobject;

import java.util.Set;

public record WatchProviderOption(
        int providerId,
        String name,
        String logoPath,
        int displayPriority,
        Set<String> availableRegions,
        boolean featured
) {
    public WatchProviderOption {
        if (providerId <= 0) {
            throw new IllegalArgumentException("providerId must be positive");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        name = name.trim();
        logoPath = logoPath == null || logoPath.isBlank() ? null : logoPath.trim();
        availableRegions = availableRegions == null ? Set.of() : Set.copyOf(availableRegions);
    }
}
