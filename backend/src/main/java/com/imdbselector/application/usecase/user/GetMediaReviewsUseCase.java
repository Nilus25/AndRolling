package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class GetMediaReviewsUseCase {
    private final ReviewRepository reviewRepository;
    private final MediaItemRepository mediaItemRepository;

    public GetMediaReviewsUseCase(
            ReviewRepository reviewRepository,
            MediaItemRepository mediaItemRepository
    ) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
    }

    public MediaReviewsResult execute(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        MediaItem mediaItem = mediaItemRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + mediaId.value()));
        Optional<UserMediaRating> activeRating = reviewRepository.findUserRating(userId, mediaId);
        List<Review> reviews = reviewRepository.findReviewsByUserAndMedia(userId, mediaId);
        return new MediaReviewsResult(mediaItem, activeRating.orElse(null), reviews);
    }

    public record MediaReviewsResult(
            MediaItem mediaItem,
            UserMediaRating activeRating,
            List<Review> reviews
    ) {
    }
}
