package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ReviewRepository {
    Review saveReview(Review review);

    Optional<Review> findReviewByIdAndUser(ReviewId reviewId, UserId userId);

    List<Review> findReviewsByUserAndMedia(UserId userId, MediaId mediaId);

    List<Review> findReviewsByUser(UserId userId, int limit, int offset);

    void updateReview(Review review);

    void deleteReview(ReviewId reviewId, UserId userId);

    Optional<Review> findLatestRatedReview(UserId userId, MediaId mediaId);

    Optional<UserMediaRating> findUserRating(UserId userId, MediaId mediaId);

    Map<MediaId, Rating> findUserRatingsByUser(UserId userId);

    Map<MediaId, LocalDate> findLastWatchedDatesByUser(UserId userId);

    List<UserMediaRating> findAllUserRatings(UserId userId);

    void upsertUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId, Rating rating, Instant updatedAt);

    boolean deleteUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId);

    void deleteAllByUserAndAdjustAggregates(UserId userId);
}
