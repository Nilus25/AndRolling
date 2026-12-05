package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record MatchedStreamingOffer(
        int providerId,
        String providerName,
        String logoPath,
        MonetizationType monetizationType,
        RegionCode regionCode
) {
    public MatchedStreamingOffer {
        if (providerId <= 0) {
            throw new IllegalArgumentException("providerId must be positive");
        }
        if (providerName == null || providerName.isBlank()) {
            throw new IllegalArgumentException("providerName must not be blank");
        }
        Objects.requireNonNull(monetizationType, "monetizationType must not be null");
        Objects.requireNonNull(regionCode, "regionCode must not be null");
        providerName = providerName.trim();
        logoPath = logoPath == null || logoPath.isBlank() ? null : logoPath.trim();
    }
}
