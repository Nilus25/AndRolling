package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record UserSubscription(int providerId, RegionCode regionCode) {
    public UserSubscription {
        if (providerId <= 0) {
            throw new IllegalArgumentException("providerId must be positive");
        }
        Objects.requireNonNull(regionCode, "regionCode must not be null");
    }

    public static UserSubscription of(int providerId, String rawRegionCode) {
        return new UserSubscription(providerId, RegionCode.of(rawRegionCode));
    }
}
