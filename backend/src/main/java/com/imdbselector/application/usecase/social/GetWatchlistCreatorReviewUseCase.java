package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class GetWatchlistCreatorReviewUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;

    public GetWatchlistCreatorReviewUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            ReviewRepository reviewRepository,
            UserRepository userRepository
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.directShareRepository = Objects.requireNonNull(directShareRepository);
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public Optional<WatchlistCreatorReview> execute(UserId actorId, WatchlistId watchlistId, MediaId mediaId) {
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                actorId,
                watchlistId
        );
        if (watchlist.official() || watchlist.ownerUserId() == null) {
            return Optional.empty();
        }
        if (!watchlist.mediaItemIds().contains(mediaId)) {
            throw new ResourceNotFoundException("Media item is not in this watchlist");
        }

        UserId creatorId = watchlist.ownerUserId();
        Optional<UserMediaRating> activeRating = reviewRepository.findUserRating(creatorId, mediaId);
        List<Review> reviews = reviewRepository.findReviewsByUserAndMedia(creatorId, mediaId);
        Review latestReview = reviews.isEmpty() ? null : reviews.getFirst();

        if (activeRating.isEmpty() && latestReview == null) {
            return Optional.empty();
        }

        String creatorName = userRepository.findNamesByIds(Set.of(creatorId))
                .getOrDefault(creatorId, "Unknown");
        BigDecimal rating = activeRating.map(r -> r.rating().value())
                .orElse(latestReview != null && latestReview.rating() != null ? latestReview.rating().value() : null);
        String reviewText = latestReview != null && latestReview.reviewText() != null
                ? latestReview.reviewText().value()
                : null;
        LocalDate watchedAt = latestReview != null ? latestReview.watchedAt() : null;
        Instant updatedAt = latestReview != null
                ? latestReview.updatedAt()
                : activeRating.map(UserMediaRating::updatedAt).orElse(null);

        return Optional.of(new WatchlistCreatorReview(
                creatorName,
                rating,
                reviewText,
                watchedAt,
                updatedAt
        ));
    }
}
