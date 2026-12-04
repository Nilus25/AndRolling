package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.user.GetMediaReviewsUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ReviewDtos {
    private ReviewDtos() {
    }

    public record UpsertReviewRequest(
            BigDecimal rating,
            String reviewText,
            LocalDate watchedAt
    ) {
    }

    public record ReviewResponse(
            UUID id,
            UUID mediaId,
            BigDecimal rating,
            String reviewText,
            LocalDate watchedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ReviewResponse from(Review review) {
            return new ReviewResponse(
                    review.id().value(),
                    review.mediaId().value(),
                    review.rating() == null ? null : review.rating().value(),
                    review.reviewText() == null ? null : review.reviewText().value(),
                    review.watchedAt(),
                    review.createdAt(),
                    review.updatedAt()
            );
        }
    }

    public record MediaReviewsResponse(
            UUID mediaId,
            BigDecimal appRating,
            int appRatingCount,
            BigDecimal userRating,
            List<ReviewResponse> reviews
    ) {
        public static MediaReviewsResponse from(GetMediaReviewsUseCase.MediaReviewsResult result) {
            MediaItem item = result.mediaItem();
            return new MediaReviewsResponse(
                    item.id().value(),
                    item.appRating(),
                    item.appRatingCount(),
                    result.activeRating() == null ? null : result.activeRating().rating().value(),
                    result.reviews().stream().map(ReviewResponse::from).toList()
            );
        }
    }

    public record UserReviewsListResponse(
            List<ReviewResponse> reviews,
            int limit,
            int offset
    ) {
    }
}
