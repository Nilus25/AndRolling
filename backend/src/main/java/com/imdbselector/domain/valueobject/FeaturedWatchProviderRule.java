package com.imdbselector.domain.valueobject;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record FeaturedWatchProviderRule(
        String providerName,
        Set<String> regions
) {
    private static final Pattern BRACKET_PATTERN = Pattern.compile("^(.+?)\\s*\\[([^\\]]*)\\]\\s*$");

    public FeaturedWatchProviderRule {
        if (providerName == null || providerName.isBlank()) {
            throw new IllegalArgumentException("providerName must not be blank");
        }
        providerName = providerName.trim();
        regions = regions == null ? Set.of() : Set.copyOf(regions);
    }

    public static FeaturedWatchProviderRule parse(String rawEntry) {
        if (rawEntry == null || rawEntry.isBlank()) {
            throw new IllegalArgumentException("Featured provider entry must not be blank");
        }
        String trimmed = rawEntry.trim();
        Matcher matcher = BRACKET_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return new FeaturedWatchProviderRule(trimmed, Set.of());
        }
        String name = matcher.group(1).trim();
        String rawRegions = matcher.group(2).trim();
        if (rawRegions.isEmpty()) {
            return new FeaturedWatchProviderRule(name, Set.of());
        }
        Set<String> parsedRegions = new LinkedHashSet<>();
        for (String token : rawRegions.split(",")) {
            String normalized = token.trim().toUpperCase(Locale.ROOT);
            if (!normalized.isEmpty()) {
                parsedRegions.add(RegionCode.of(normalized).value());
            }
        }
        return new FeaturedWatchProviderRule(name, parsedRegions);
    }

    public boolean appliesToRegion(String regionCode) {
        if (regions.isEmpty()) {
            return true;
        }
        if (regionCode == null || regionCode.isBlank()) {
            return false;
        }
        return regions.contains(regionCode.trim().toUpperCase(Locale.ROOT));
    }

    public boolean matchesProviderName(String candidateName) {
        return candidateName != null
                && Objects.equals(providerName.toLowerCase(Locale.ROOT), candidateName.trim().toLowerCase(Locale.ROOT));
    }
}
