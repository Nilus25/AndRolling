package com.imdbselector.application.usecase.social;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record WatchlistCreatorReview(
        String creatorName,
        BigDecimal rating,
        String reviewText,
        LocalDate watchedAt,
        Instant updatedAt
) {
}
