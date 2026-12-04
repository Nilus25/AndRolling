package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class UpdateReviewUseCase {
    private final ReviewRepository reviewRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public UpdateReviewUseCase(
            ReviewRepository reviewRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Review execute(
            UserId userId,
            ReviewId reviewId,
            BigDecimal rawRating,
            String rawReviewText,
            LocalDate watchedAt
    ) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(reviewId, "reviewId must not be null");

        Rating nextRating = rawRating == null ? null : Rating.ofOneDecimal(rawRating);
        ReviewText nextReviewText = ReviewText.ofNullable(rawReviewText);
        if (nextRating == null && nextReviewText == null) {
            throw new IllegalArgumentException("Provide at least a rating or a review");
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        if (watchedAt != null) {
            CreateReviewUseCase.validateWatchedAt(watchedAt, today);
        }

        return transactionPort.inTransaction(() -> {
            Review existing = reviewRepository.findReviewByIdAndUser(reviewId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + reviewId.value()));

            List<Review> allForMedia = reviewRepository.findReviewsByUserAndMedia(userId, existing.mediaId());
            if (allForMedia.isEmpty() || !allForMedia.getFirst().id().equals(reviewId)) {
                throw new UnprocessableEntityException("Only the latest review for a title can be edited");
            }

            Instant now = clock.instant();
            Review updated = existing.update(nextRating, nextReviewText, watchedAt, now);
            reviewRepository.updateReview(updated);

            Optional<Review> latestRated = reviewRepository.findLatestRatedReview(userId, existing.mediaId());
            if (latestRated.isPresent()) {
                reviewRepository.upsertUserRatingAndAdjustAggregate(
                        userId, existing.mediaId(), latestRated.get().rating(), now);
            } else {
                reviewRepository.deleteUserRatingAndAdjustAggregate(userId, existing.mediaId());
            }
            return updated;
        });
    }
}
