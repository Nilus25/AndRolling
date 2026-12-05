package com.imdbselector.application.usecase.selection;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;

import java.util.List;

public record SelectionResult(
        MediaItem picked,
        List<MediaItem> reelCandidates,
        List<MatchedStreamingOffer> matchedOffers
) {
    public SelectionResult {
        matchedOffers = matchedOffers == null ? List.of() : List.copyOf(matchedOffers);
    }

    public SelectionResult(MediaItem picked, List<MediaItem> reelCandidates) {
        this(picked, reelCandidates, List.of());
    }
}
