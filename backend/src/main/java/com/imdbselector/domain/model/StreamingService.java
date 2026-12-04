package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;

public record StreamingService(
        int tmdbProviderId,
        String name,
        String logoPath
) {
    public static final int MAX_PROVIDER_NAME_LENGTH = 128;

    public StreamingService {
        CatalogText.requirePositive(tmdbProviderId, "tmdbProviderId");
        name = CatalogText.requireText(name, MAX_PROVIDER_NAME_LENGTH, "provider name");
        logoPath = CatalogText.trimToNull(logoPath, CatalogText.MAX_PATH_LENGTH);
    }
}
