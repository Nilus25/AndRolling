package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.Objects;

public record UserMediaRating(
        UserId userId,
        MediaId mediaId,
        Rating rating,
        Instant updatedAt
) {
    public UserMediaRating {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }
}
