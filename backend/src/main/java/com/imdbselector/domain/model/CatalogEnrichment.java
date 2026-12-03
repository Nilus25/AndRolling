package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CreditRole;
import com.imdbselector.domain.valueobject.MonetizationType;
import com.imdbselector.domain.valueobject.StudioKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record CatalogEnrichment(
        String backdropPath,
        String tagline,
        String trailerYoutubeKey,
        BigDecimal tmdbPopularity,
        Integer numberOfSeasons,
        Integer numberOfEpisodes,
        String seriesStatus,
        String awardsText,
        CollectionRef collection,
        List<CreditEntry> credits,
        List<StudioEntry> studios,
        List<RegionWatchAvailability> watchRegions,
        List<SystemTagSeed> tags,
        Instant tmdbEnrichedAt,
        Instant tmdbExpiresAt
) {
    public static final int MAX_PATH_LENGTH = 255;
    public static final int MAX_TAGLINE_LENGTH = 500;
    public static final int MAX_SERIES_STATUS_LENGTH = 32;
    public static final int MAX_AWARDS_LENGTH = 500;
    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_PROVIDER_NAME_LENGTH = 128;
    public static final int MAX_JUSTWATCH_LINK_LENGTH = 512;
    public static final int MAX_TAG_LENGTH = 64;
    private static final Pattern YOUTUBE_KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{6,32}$");

    public CatalogEnrichment {
        backdropPath = trimToNull(backdropPath, MAX_PATH_LENGTH);
        tagline = trimToNull(tagline, MAX_TAGLINE_LENGTH);
        trailerYoutubeKey = validateYoutubeKey(trailerYoutubeKey);
        if (tmdbPopularity != null && tmdbPopularity.signum() < 0) {
            tmdbPopularity = BigDecimal.ZERO;
        }
        if (numberOfSeasons != null && numberOfSeasons < 0) {
            numberOfSeasons = null;
        }
        if (numberOfEpisodes != null && numberOfEpisodes < 0) {
            numberOfEpisodes = null;
        }
        seriesStatus = trimToNull(seriesStatus, MAX_SERIES_STATUS_LENGTH);
        awardsText = trimToNull(awardsText, MAX_AWARDS_LENGTH);
        credits = credits == null ? List.of() : List.copyOf(credits);
        studios = studios == null ? List.of() : List.copyOf(studios);
        watchRegions = watchRegions == null ? List.of() : List.copyOf(watchRegions);
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    public static CatalogEnrichment empty() {
        return new CatalogEnrichment(
                null, null, null, null, null, null, null, null,
                null, List.of(), List.of(), List.of(), List.of(), null, null
        );
    }

    public CatalogEnrichment withAwardsText(String newAwardsText) {
        return new CatalogEnrichment(
                backdropPath,
                tagline,
                trailerYoutubeKey,
                tmdbPopularity,
                numberOfSeasons,
                numberOfEpisodes,
                seriesStatus,
                newAwardsText,
                collection,
                credits,
                studios,
                watchRegions,
                tags,
                tmdbEnrichedAt,
                tmdbExpiresAt
        );
    }

    public CatalogEnrichment withCollection(CollectionRef resolvedCollection) {
        return new CatalogEnrichment(
                backdropPath,
                tagline,
                trailerYoutubeKey,
                tmdbPopularity,
                numberOfSeasons,
                numberOfEpisodes,
                seriesStatus,
                awardsText,
                resolvedCollection,
                credits,
                studios,
                watchRegions,
                tags,
                tmdbEnrichedAt,
                tmdbExpiresAt
        );
    }

    private static String validateYoutubeKey(String rawKey) {
        String trimmed = trimToNull(rawKey, 32);
        if (trimmed == null || !YOUTUBE_KEY_PATTERN.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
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

    public record CollectionRef(
            long tmdbCollectionId,
            String name,
            String posterPath,
            Integer totalParts,
            Integer position
    ) {
        public CollectionRef {
            if (tmdbCollectionId <= 0) {
                throw new IllegalArgumentException("tmdbCollectionId must be positive");
            }
            name = Objects.requireNonNull(trimToNull(name, MAX_NAME_LENGTH), "collection name must not be blank");
            posterPath = trimToNull(posterPath, MAX_PATH_LENGTH);
            if (totalParts != null && totalParts <= 0) {
                totalParts = null;
            }
            if (position != null && position <= 0) {
                position = null;
            }
        }
    }

    public record CreditEntry(
            long tmdbPersonId,
            String name,
            String profilePath,
            CreditRole role,
            Short billingOrder
    ) {
        public CreditEntry {
            if (tmdbPersonId <= 0) {
                throw new IllegalArgumentException("tmdbPersonId must be positive");
            }
            name = Objects.requireNonNull(trimToNull(name, MAX_NAME_LENGTH), "person name must not be blank");
            profilePath = trimToNull(profilePath, MAX_PATH_LENGTH);
            Objects.requireNonNull(role, "role must not be null");
        }
    }

    public record StudioEntry(
            long tmdbCompanyId,
            StudioKind kind,
            String name,
            String logoPath
    ) {
        public StudioEntry {
            if (tmdbCompanyId <= 0) {
                throw new IllegalArgumentException("tmdbCompanyId must be positive");
            }
            Objects.requireNonNull(kind, "kind must not be null");
            name = Objects.requireNonNull(trimToNull(name, MAX_NAME_LENGTH), "studio name must not be blank");
            logoPath = trimToNull(logoPath, MAX_PATH_LENGTH);
        }
    }

    public record WatchProviderEntry(
            int tmdbProviderId,
            String name,
            String logoPath,
            MonetizationType monetizationType
    ) {
        public WatchProviderEntry {
            if (tmdbProviderId <= 0) {
                throw new IllegalArgumentException("tmdbProviderId must be positive");
            }
            name = Objects.requireNonNull(trimToNull(name, MAX_PROVIDER_NAME_LENGTH), "provider name must not be blank");
            logoPath = trimToNull(logoPath, MAX_PATH_LENGTH);
            Objects.requireNonNull(monetizationType, "monetizationType must not be null");
        }
    }

    public record RegionWatchAvailability(
            String regionCode,
            String justwatchLink,
            List<WatchProviderEntry> providers,
            Instant fetchedAt,
            Instant expiresAt
    ) {
        public RegionWatchAvailability {
            regionCode = Objects.requireNonNull(trimToNull(regionCode, 2), "regionCode must not be blank")
                    .toUpperCase(Locale.ROOT);
            if (regionCode.length() != 2) {
                throw new IllegalArgumentException("regionCode must be 2 characters");
            }
            String normalizedLink = trimToNull(justwatchLink, MAX_JUSTWATCH_LINK_LENGTH);
            justwatchLink = (normalizedLink != null && normalizedLink.startsWith("https://"))
                    ? normalizedLink
                    : null;
            providers = providers == null ? List.of() : List.copyOf(providers);
            Objects.requireNonNull(fetchedAt, "fetchedAt must not be null");
            Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        }
    }

    public record SystemTagSeed(
            long tmdbKeywordId,
            String slug,
            String label
    ) {
        public SystemTagSeed {
            if (tmdbKeywordId <= 0) {
                throw new IllegalArgumentException("tmdbKeywordId must be positive");
            }
            slug = Objects.requireNonNull(trimToNull(slug, MAX_TAG_LENGTH), "slug must not be blank");
            label = Objects.requireNonNull(trimToNull(label, MAX_TAG_LENGTH), "label must not be blank");
        }
    }
}
