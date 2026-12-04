package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;

public final class ListUserReviewsUseCase {
    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;

    private final ReviewRepository reviewRepository;

    public ListUserReviewsUseCase(ReviewRepository reviewRepository) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
    }

    public List<Review> execute(UserId userId, int limit, int offset) {
        Objects.requireNonNull(userId, "userId must not be null");
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
        if (offset < 0) {
            throw new IllegalArgumentException("offset must be >= 0");
        }
        return reviewRepository.findReviewsByUser(userId, limit, offset);
    }
}
