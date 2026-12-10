package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InMemoryReviewRepository implements ReviewRepository {
    private final Map<ReviewId, Review> reviews = new LinkedHashMap<>();
    private final Map<String, UserMediaRating> ratings = new LinkedHashMap<>();

    private static String key(UserId userId, MediaId mediaId) {
        return userId.value() + ":" + mediaId.value();
    }

    @Override
    public Review saveReview(Review review) {
        reviews.put(review.id(), review);
        return review;
    }

    @Override
    public Optional<Review> findReviewByIdAndUser(ReviewId reviewId, UserId userId) {
        Review found = reviews.get(reviewId);
        return (found != null && found.userId().equals(userId)) ? Optional.of(found) : Optional.empty();
    }

    @Override
    public List<Review> findReviewsByUserAndMedia(UserId userId, MediaId mediaId) {
        return reviews.values().stream()
                .filter(r -> r.userId().equals(userId) && r.mediaId().equals(mediaId))
                .sorted(Comparator.comparing(Review::watchedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Review::createdAt)
                        .reversed())
                .toList();
    }

    @Override
    public List<Review> findReviewsByUser(UserId userId, int limit, int offset) {
        return reviews.values().stream()
                .filter(r -> r.userId().equals(userId))
                .sorted(Comparator.comparing(Review::watchedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Review::createdAt)
                        .reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public void updateReview(Review review) {
        reviews.put(review.id(), review);
    }

    @Override
    public void deleteReview(ReviewId reviewId, UserId userId) {
        Review existing = reviews.get(reviewId);
        if (existing != null && existing.userId().equals(userId)) {
            reviews.remove(reviewId);
        }
    }

    @Override
    public Optional<Review> findLatestRatedReview(UserId userId, MediaId mediaId) {
        return findReviewsByUserAndMedia(userId, mediaId).stream()
                .filter(r -> r.rating() != null)
                .findFirst();
    }

    @Override
    public Optional<UserMediaRating> findUserRating(UserId userId, MediaId mediaId) {
        return Optional.ofNullable(ratings.get(key(userId, mediaId)));
    }

    @Override
    public Map<MediaId, Rating> findUserRatingsByUser(UserId userId) {
        Map<MediaId, Rating> result = new HashMap<>();
        ratings.values().stream()
                .filter(r -> r.userId().equals(userId))
                .forEach(r -> result.put(r.mediaId(), r.rating()));
        return result;
    }

    @Override
    public Map<MediaId, LocalDate> findLastWatchedDatesByUser(UserId userId) {
        Map<MediaId, LocalDate> result = new HashMap<>();
        for (Review review : reviews.values()) {
            if (review.userId().equals(userId) && review.watchedAt() != null) {
                result.merge(review.mediaId(), review.watchedAt(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        return result;
    }

    @Override
    public List<UserMediaRating> findAllUserRatings(UserId userId) {
        return new ArrayList<>(ratings.values().stream().filter(r -> r.userId().equals(userId)).toList());
    }

    @Override
    public void upsertUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId, Rating rating, Instant updatedAt) {
        ratings.put(key(userId, mediaId), new UserMediaRating(userId, mediaId, rating, updatedAt));
    }

    @Override
    public boolean deleteUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId) {
        return ratings.remove(key(userId, mediaId)) != null;
    }

    @Override
    public void deleteAllByUserAndAdjustAggregates(UserId userId) {
        ratings.entrySet().removeIf(e -> e.getValue().userId().equals(userId));
        reviews.entrySet().removeIf(e -> e.getValue().userId().equals(userId));
    }
}
