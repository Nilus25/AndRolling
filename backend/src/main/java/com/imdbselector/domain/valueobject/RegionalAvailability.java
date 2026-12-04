package com.imdbselector.domain.valueobject;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record RegionalAvailability(
        RegionCode region,
        String justWatchLink,
        List<StreamingOffer> offers,
        Instant fetchedAt,
        Instant expiresAt
) {
    public static final int MAX_JUSTWATCH_LINK_LENGTH = 512;

    public RegionalAvailability {
        Objects.requireNonNull(region, "region must not be null");
        String normalizedLink = CatalogText.trimToNull(justWatchLink, MAX_JUSTWATCH_LINK_LENGTH);
        justWatchLink = (normalizedLink != null && normalizedLink.startsWith("https://"))
                ? normalizedLink
                : null;
        offers = offers == null ? List.of() : List.copyOf(offers);
        Objects.requireNonNull(fetchedAt, "fetchedAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (expiresAt.isBefore(fetchedAt)) {
            throw new IllegalArgumentException("expiresAt must not be before fetchedAt");
        }
    }
}
