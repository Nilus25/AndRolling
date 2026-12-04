package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.valueobject.MediaId;

import java.util.Optional;

public interface CatalogEnrichmentRepositoryPort {

    void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment);

    void saveOmdbAwards(MediaId mediaId, String awardsText);

    Optional<Franchise> findFranchise(long tmdbCollectionId);

    void saveFranchise(Franchise franchise);
}
