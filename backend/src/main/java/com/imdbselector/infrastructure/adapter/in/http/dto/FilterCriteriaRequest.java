package com.imdbselector.infrastructure.adapter.in.http.dto;

import java.math.BigDecimal;
import java.util.List;

public record FilterCriteriaRequest(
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
        String query,
        String quickSearch,
        List<String> originCountries,
        List<String> certifications,
        List<String> originalLanguages,
        Integer minSeasons,
        Integer maxSeasons,
        List<String> seriesStatuses,
        boolean excludeSequels,
        boolean onlyOnMySubscriptions,
        String watchRegion,
        List<UserDtos.SubscriptionDto> subscriptions
) {
    public static FilterCriteriaRequest empty() {
        return new FilterCriteriaRequest(
                null, null, null, null, null, null, null, null,
                null, null, null, false, false, null, null,
                null, null, null, null, null, null, false, false, null, null
        );
    }
}
