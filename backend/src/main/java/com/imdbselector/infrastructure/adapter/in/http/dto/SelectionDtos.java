package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.selection.SelectionResult;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.util.List;

public final class SelectionDtos {
    private SelectionDtos() {
    }

    public record SelectionResponse(
            MediaItemResponse picked,
            List<MediaItemResponse> reelCandidates,
            List<WatchlistDtos.MatchedOfferResponse> matchedOffers
    ) {
        public SelectionResponse(MediaItemResponse picked, List<MediaItemResponse> reelCandidates) {
            this(picked, reelCandidates, List.of());
        }

        public static SelectionResponse from(SelectionResult result) {
            return from(result, ScoreSourcePreference.OMDB);
        }

        public static SelectionResponse from(SelectionResult result, ScoreSourcePreference preference) {
            return new SelectionResponse(
                    MediaItemResponse.from(result.picked(), preference),
                    result.reelCandidates().stream()
                            .map(item -> MediaItemResponse.from(item, preference))
                            .toList(),
                    result.matchedOffers().stream()
                            .map(WatchlistDtos.MatchedOfferResponse::from)
                            .toList()
            );
        }
    }
}
