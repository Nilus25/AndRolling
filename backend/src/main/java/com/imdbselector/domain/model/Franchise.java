package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;

import java.time.Instant;
import java.util.Objects;

public record Franchise(
        long tmdbCollectionId,
        String name,
        String posterPath,
        Integer totalParts,
        Instant fetchedAt,
        Instant expiresAt
) {
    public Franchise {
        CatalogText.requirePositive(tmdbCollectionId, "tmdbCollectionId");
        name = CatalogText.requireText(name, CatalogText.MAX_NAME_LENGTH, "franchise name");
        posterPath = CatalogText.trimToNull(posterPath, CatalogText.MAX_PATH_LENGTH);
        if (totalParts != null && totalParts <= 0) {
            totalParts = null;
        }
        Objects.requireNonNull(fetchedAt, "fetchedAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (expiresAt.isBefore(fetchedAt)) {
            throw new IllegalArgumentException("expiresAt must not be before fetchedAt");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Franchise that)) {
            return false;
        }
        return this.tmdbCollectionId == that.tmdbCollectionId;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(tmdbCollectionId);
    }
}
