package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class DeleteReviewUseCase {
    private final ReviewRepository reviewRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public DeleteReviewUseCase(
            ReviewRepository reviewRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void execute(UserId userId, ReviewId reviewId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(reviewId, "reviewId must not be null");

        transactionPort.inTransaction(() -> {
            Review existing = reviewRepository.findReviewByIdAndUser(reviewId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + reviewId.value()));

            reviewRepository.deleteReview(reviewId, userId);

            if (existing.rating() != null) {
                Optional<Review> fallback = reviewRepository.findLatestRatedReview(userId, existing.mediaId());
                Instant now = clock.instant();
                if (fallback.isPresent()) {
                    reviewRepository.upsertUserRatingAndAdjustAggregate(
                            userId, existing.mediaId(), fallback.get().rating(), now);
                } else {
                    reviewRepository.deleteUserRatingAndAdjustAggregate(userId, existing.mediaId());
                }
            }
        });
    }
}
