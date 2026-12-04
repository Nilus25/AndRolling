package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;

import java.util.Optional;

public interface CatalogEnrichmentReadPort {

    Optional<MediaDetails> findDetails(MediaId mediaId, RegionCode watchRegion);
}
