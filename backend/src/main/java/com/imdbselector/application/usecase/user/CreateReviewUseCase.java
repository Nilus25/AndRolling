package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;

public final class CreateReviewUseCase {
    private static final LocalDate MIN_WATCHED_DATE = LocalDate.of(1888, 1, 1);

    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateReviewUseCase(
            ReviewRepository reviewRepository,
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Review execute(
            UserId userId,
            MediaId mediaId,
            BigDecimal rawRating,
            String rawReviewText,
            LocalDate watchedAt
    ) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        Rating rating = rawRating == null ? null : Rating.ofOneDecimal(rawRating);
        ReviewText reviewText = ReviewText.ofNullable(rawReviewText);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        LocalDate effectiveWatchedAt = watchedAt == null ? today : watchedAt;
        validateWatchedAt(effectiveWatchedAt, today);

        if (rating == null && reviewText == null && watchedAt == null) {
            throw new IllegalArgumentException("Provide at least a rating, review text, or watched date");
        }

        return transactionPort.inTransaction(() -> {
            userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
            mediaItemRepository.findById(mediaId)
                    .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + mediaId.value()));

            Instant now = clock.instant();
            userRepository.addSeenMedia(userId, mediaId, now);

            Review review = Review.create(userId, mediaId, rating, reviewText, effectiveWatchedAt, now);
            Review saved = reviewRepository.saveReview(review);

            if (rating != null) {
                reviewRepository.upsertUserRatingAndAdjustAggregate(userId, mediaId, rating, now);
            }
            return saved;
        });
    }

    static void validateWatchedAt(LocalDate watchedAt, LocalDate today) {
        if (watchedAt.isBefore(MIN_WATCHED_DATE) || watchedAt.isAfter(today.plusDays(1))) {
            throw new IllegalArgumentException("watchedAt must be between " + MIN_WATCHED_DATE + " and " + today.plusDays(1));
        }
    }
}
