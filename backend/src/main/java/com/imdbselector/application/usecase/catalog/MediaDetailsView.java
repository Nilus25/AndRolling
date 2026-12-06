package com.imdbselector.application.usecase.catalog;

import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
            LocalDate lastWatchedAt,
            List<WatchlistId> containingWatchlistIds
    ) {
        public UserMediaRelation(
                boolean seen,
                boolean inProgress,
                BigDecimal userRating,
                LocalDate lastWatchedAt
        ) {
            this(seen, inProgress, userRating, lastWatchedAt, List.of());
        }

        public UserMediaRelation {
            containingWatchlistIds = containingWatchlistIds == null ? List.of() : List.copyOf(containingWatchlistIds);
        }
    }
}
