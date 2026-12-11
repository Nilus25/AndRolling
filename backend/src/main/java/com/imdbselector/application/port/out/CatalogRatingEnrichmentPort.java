package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;

import java.util.Optional;

public interface CatalogRatingEnrichmentPort {

    record RatingEnrichment(MediaItem item, String awardsText) {
    }

    Optional<RatingEnrichment> enrichRatings(MediaItem existing);
}
