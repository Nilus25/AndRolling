package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.selection.SelectionResult;

import java.math.BigDecimal;
import java.util.List;

public final class SelectionDtos {
    private SelectionDtos() {
    }

    public record SelectRequest(
            BigDecimal minRating,
            BigDecimal maxRating,
            Integer minYear,
            Integer maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            List<String> genres,
            List<String> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            String query
    ) {
        public static SelectRequest empty() {
            return new SelectRequest(null, null, null, null, null, null, null, null, null, null, null, false, null);
        }
    }

    public record SelectionResponse(
            MediaItemResponse picked,
            List<MediaItemResponse> reelCandidates
    ) {
        public static SelectionResponse from(SelectionResult result) {
            return new SelectionResponse(
                    MediaItemResponse.from(result.picked()),
                    result.reelCandidates().stream().map(MediaItemResponse::from).toList()
            );
        }
    }
}
