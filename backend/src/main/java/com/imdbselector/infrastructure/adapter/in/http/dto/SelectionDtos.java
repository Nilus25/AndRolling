package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.selection.SelectionResult;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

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
            boolean startedOnly,
            String query
    ) {
        public SelectRequest(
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
            this(minRating, maxRating, minYear, maxYear, minRuntime, maxRuntime, minVotes, maxVotes,
                    genres, mediaTypes, keywords, excludeSeen, false, query);
        }

        public static SelectRequest empty() {
            return new SelectRequest(null, null, null, null, null, null, null, null, null, null, null, false, false, null);
        }
    }

    public record SelectionResponse(
            MediaItemResponse picked,
            List<MediaItemResponse> reelCandidates
    ) {
        public static SelectionResponse from(SelectionResult result) {
            return from(result, ScoreSourcePreference.OMDB);
        }

        public static SelectionResponse from(SelectionResult result, ScoreSourcePreference preference) {
            return new SelectionResponse(
                    MediaItemResponse.from(result.picked(), preference),
                    result.reelCandidates().stream()
                            .map(item -> MediaItemResponse.from(item, preference))
                            .toList()
            );
        }
    }
}
