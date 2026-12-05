package com.imdbselector.application.usecase.catalog;

import com.imdbselector.domain.model.MediaDetails;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record MediaDetailsView(
        MediaDetails details,
        UserMediaRelation userRelation
) {
    public MediaDetailsView {
        Objects.requireNonNull(details, "details must not be null");
    }

    public record UserMediaRelation(
            boolean seen,
            boolean inProgress,
            BigDecimal userRating,
            LocalDate lastWatchedAt
    ) {
    }
}
