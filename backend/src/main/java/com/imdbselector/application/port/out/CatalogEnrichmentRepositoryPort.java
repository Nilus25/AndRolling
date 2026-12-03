package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.valueobject.MediaId;

import java.time.Instant;
import java.util.Optional;

public interface CatalogEnrichmentRepositoryPort {

    void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment);

    void saveOmdbAwards(MediaId mediaId, String awardsText);

    Optional<CollectionCacheEntry> findCollection(long tmdbCollectionId);

    void saveCollection(CollectionCacheEntry collection);

    record CollectionCacheEntry(
            long tmdbCollectionId,
            String name,
            String posterPath,
            Integer totalParts,
            Instant fetchedAt,
            Instant expiresAt
    ) {
    }
}
