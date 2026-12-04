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
    public Review {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(watchedAt, "watchedAt must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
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
                nextWatchedAt == null ? this.watchedAt : nextWatchedAt,
                this.createdAt,
                now
        );
    }
}
