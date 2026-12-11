package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record Review(
        ReviewId id,
        UserId userId,
        MediaId mediaId,
        Rating rating,
        ReviewText reviewText,
        LocalDate watchedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static final LocalDate MIN_WATCHED_DATE = LocalDate.of(1888, 1, 1);

    public Review {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        if (rating == null && reviewText == null) {
            throw new IllegalArgumentException("Provide at least a rating or a review");
        }
    }

    public static void validateWatchedAt(LocalDate watchedAt, LocalDate today) {
        Objects.requireNonNull(today, "today must not be null");
        if (watchedAt != null && (watchedAt.isBefore(MIN_WATCHED_DATE) || watchedAt.isAfter(today.plusDays(1)))) {
            throw new IllegalArgumentException(
                    "watchedAt must be between " + MIN_WATCHED_DATE + " and " + today.plusDays(1));
        }
    }

    public static LocalDate sanitizeWatchedAt(LocalDate raw, LocalDate today) {
        Objects.requireNonNull(today, "today must not be null");
        if (raw == null || raw.isBefore(MIN_WATCHED_DATE) || raw.isAfter(today.plusDays(1))) {
            return null;
        }
        return raw;
    }

    public static Review create(
            UserId userId,
            MediaId mediaId,
            Rating rating,
            ReviewText reviewText,
            LocalDate watchedAt,
            Instant now
    ) {
        return new Review(
                ReviewId.random(),
                userId,
                mediaId,
                rating,
                reviewText,
                watchedAt,
                now,
                now
        );
    }

    public Review update(Rating nextRating, ReviewText nextReviewText, LocalDate nextWatchedAt, Instant now) {
        return new Review(
                this.id,
                this.userId,
                this.mediaId,
                nextRating,
                nextReviewText,
                nextWatchedAt,
                this.createdAt,
                now
        );
    }
}
