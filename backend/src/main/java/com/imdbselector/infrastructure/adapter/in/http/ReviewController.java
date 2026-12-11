package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.user.CreateReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteUserRatingUseCase;
import com.imdbselector.application.usecase.user.GetMediaReviewsUseCase;
import com.imdbselector.application.usecase.user.ListUserReviewsUseCase;
import com.imdbselector.application.usecase.user.UpdateReviewUseCase;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.ReviewDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;

public final class ReviewController {
    private final CreateReviewUseCase createReview;
    private final UpdateReviewUseCase updateReview;
    private final DeleteReviewUseCase deleteReview;
    private final DeleteUserRatingUseCase deleteUserRating;
    private final GetMediaReviewsUseCase getMediaReviews;
    private final ListUserReviewsUseCase listUserReviews;
    private final AuthRequestContext authContext;

    public ReviewController(
            CreateReviewUseCase createReview,
            UpdateReviewUseCase updateReview,
            DeleteReviewUseCase deleteReview,
            DeleteUserRatingUseCase deleteUserRating,
            GetMediaReviewsUseCase getMediaReviews,
            ListUserReviewsUseCase listUserReviews,
            AuthRequestContext authContext
    ) {
        this.createReview = Objects.requireNonNull(createReview);
        this.updateReview = Objects.requireNonNull(updateReview);
        this.deleteReview = Objects.requireNonNull(deleteReview);
        this.deleteUserRating = Objects.requireNonNull(deleteUserRating);
        this.getMediaReviews = Objects.requireNonNull(getMediaReviews);
        this.listUserReviews = Objects.requireNonNull(listUserReviews);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/users/me/reviews", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            int limit = parseIntParam("limit", ctx.queryParam("limit"), ListUserReviewsUseCase.DEFAULT_LIMIT);
            int offset = parseIntParam("offset", ctx.queryParam("offset"), 0);
            List<ReviewDtos.ReviewResponse> reviews = listUserReviews.execute(userId, limit, offset)
                    .stream()
                    .map(ReviewDtos.ReviewResponse::from)
                    .toList();
            ctx.json(new ReviewDtos.UserReviewsListResponse(reviews, limit, offset));
        });

        app.get("/api/users/me/media/{mediaId}/reviews", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            GetMediaReviewsUseCase.MediaReviewsResult result = getMediaReviews.execute(userId, mediaId);
            ctx.json(ReviewDtos.MediaReviewsResponse.from(result));
        });

        app.post("/api/users/me/media/{mediaId}/reviews", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            ReviewDtos.UpsertReviewRequest body = ctx.bodyAsClass(ReviewDtos.UpsertReviewRequest.class);
            if (body == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            Review created = createReview.execute(
                    userId,
                    mediaId,
                    body.rating(),
                    body.reviewText(),
                    body.watchedAt()
            );
            ctx.status(201).json(ReviewDtos.ReviewResponse.from(created));
        });

        app.patch("/api/users/me/reviews/{reviewId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ReviewId reviewId = ReviewId.of(ctx.pathParam("reviewId"));
            ReviewDtos.UpsertReviewRequest body = ctx.bodyAsClass(ReviewDtos.UpsertReviewRequest.class);
            if (body == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            Review updated = updateReview.execute(
                    userId,
                    reviewId,
                    body.rating(),
                    body.reviewText(),
                    body.watchedAt()
            );
            ctx.json(ReviewDtos.ReviewResponse.from(updated));
        });

        app.delete("/api/users/me/reviews/{reviewId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ReviewId reviewId = ReviewId.of(ctx.pathParam("reviewId"));
            deleteReview.execute(userId, reviewId);
            ctx.status(204);
        });

        app.delete("/api/users/me/ratings/{mediaId}", ctx -> {
            ctx.header("Cache-Control", "no-store");
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            deleteUserRating.execute(userId, mediaId);
            ctx.status(204);
        });
    }

    private static int parseIntParam(String paramName, String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid integer for '" + paramName + "': " + raw);
        }
    }
}
