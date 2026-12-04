package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.jooq.tables.records.UserMediaRatingsRecord;
import com.imdbselector.infrastructure.jooq.tables.records.UserReviewsRecord;
import org.jooq.DSLContext;
import org.jooq.Record2;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_MEDIA_RATINGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_REVIEWS;

public final class JooqReviewRepository implements ReviewRepository {
    private final DSLContext dsl;

    public JooqReviewRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Review saveReview(Review review) {
        Objects.requireNonNull(review, "review must not be null");
        OffsetDateTime createdAt = review.createdAt().atOffset(ZoneOffset.UTC);
        OffsetDateTime updatedAt = review.updatedAt().atOffset(ZoneOffset.UTC);
        dsl.insertInto(USER_REVIEWS)
                .set(USER_REVIEWS.ID, review.id().value())
                .set(USER_REVIEWS.USER_ID, review.userId().value())
                .set(USER_REVIEWS.MEDIA_ID, review.mediaId().value())
                .set(USER_REVIEWS.RATING, review.rating() == null ? null : review.rating().value())
                .set(USER_REVIEWS.REVIEW_TEXT, review.reviewText() == null ? null : review.reviewText().value())
                .set(USER_REVIEWS.WATCHED_AT, review.watchedAt())
                .set(USER_REVIEWS.CREATED_AT, createdAt)
                .set(USER_REVIEWS.UPDATED_AT, updatedAt)
                .execute();
        return review;
    }

    @Override
    public Optional<Review> findReviewByIdAndUser(ReviewId reviewId, UserId userId) {
        Objects.requireNonNull(reviewId, "reviewId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        return dsl.selectFrom(USER_REVIEWS)
                .where(USER_REVIEWS.ID.eq(reviewId.value()))
                .and(USER_REVIEWS.USER_ID.eq(userId.value()))
                .fetchOptional(JooqReviewRepository::mapReview);
    }

    @Override
    public List<Review> findReviewsByUserAndMedia(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        return dsl.selectFrom(USER_REVIEWS)
                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                .and(USER_REVIEWS.MEDIA_ID.eq(mediaId.value()))
                .orderBy(USER_REVIEWS.WATCHED_AT.desc().nullsLast(), USER_REVIEWS.CREATED_AT.desc())
                .fetch(JooqReviewRepository::mapReview);
    }

    @Override
    public List<Review> findReviewsByUser(UserId userId, int limit, int offset) {
        Objects.requireNonNull(userId, "userId must not be null");
        return dsl.selectFrom(USER_REVIEWS)
                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                .orderBy(USER_REVIEWS.WATCHED_AT.desc().nullsLast(), USER_REVIEWS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch(JooqReviewRepository::mapReview);
    }

    @Override
    public void updateReview(Review review) {
        Objects.requireNonNull(review, "review must not be null");
        OffsetDateTime updatedAt = review.updatedAt().atOffset(ZoneOffset.UTC);
        dsl.update(USER_REVIEWS)
                .set(USER_REVIEWS.RATING, review.rating() == null ? null : review.rating().value())
                .set(USER_REVIEWS.REVIEW_TEXT, review.reviewText() == null ? null : review.reviewText().value())
                .set(USER_REVIEWS.WATCHED_AT, review.watchedAt())
                .set(USER_REVIEWS.UPDATED_AT, updatedAt)
                .where(USER_REVIEWS.ID.eq(review.id().value()))
                .and(USER_REVIEWS.USER_ID.eq(review.userId().value()))
                .execute();
    }

    @Override
    public void deleteReview(ReviewId reviewId, UserId userId) {
        Objects.requireNonNull(reviewId, "reviewId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        dsl.deleteFrom(USER_REVIEWS)
                .where(USER_REVIEWS.ID.eq(reviewId.value()))
                .and(USER_REVIEWS.USER_ID.eq(userId.value()))
                .execute();
    }

    @Override
    public Optional<Review> findLatestRatedReview(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        return dsl.selectFrom(USER_REVIEWS)
                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                .and(USER_REVIEWS.MEDIA_ID.eq(mediaId.value()))
                .and(USER_REVIEWS.RATING.isNotNull())
                .orderBy(USER_REVIEWS.WATCHED_AT.desc().nullsLast(), USER_REVIEWS.CREATED_AT.desc())
                .limit(1)
                .fetchOptional(JooqReviewRepository::mapReview);
    }

    @Override
    public Optional<UserMediaRating> findUserRating(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        return dsl.selectFrom(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(mediaId.value()))
                .fetchOptional(JooqReviewRepository::mapUserRating);
    }

    @Override
    public Map<MediaId, Rating> findUserRatingsByUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Map<MediaId, Rating> result = new HashMap<>();
        dsl.select(USER_MEDIA_RATINGS.MEDIA_ID, USER_MEDIA_RATINGS.RATING)
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .fetch()
                .forEach(record -> {
                    MediaId mediaId = new MediaId(record.get(USER_MEDIA_RATINGS.MEDIA_ID));
                    Rating rating = new Rating(record.get(USER_MEDIA_RATINGS.RATING));
                    result.put(mediaId, rating);
                });
        return result;
    }

    @Override
    public Map<MediaId, LocalDate> findLastWatchedDatesByUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Map<MediaId, LocalDate> result = new HashMap<>();
        dsl.select(USER_REVIEWS.MEDIA_ID, DSL.max(USER_REVIEWS.WATCHED_AT))
                .from(USER_REVIEWS)
                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                .groupBy(USER_REVIEWS.MEDIA_ID)
                .fetch()
                .forEach(record -> {
                    MediaId mediaId = new MediaId(record.value1());
                    LocalDate watchedAt = record.value2();
                    if (watchedAt != null) {
                        result.put(mediaId, watchedAt);
                    }
                });
        return result;
    }

    @Override
    public List<UserMediaRating> findAllUserRatings(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return dsl.selectFrom(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .orderBy(USER_MEDIA_RATINGS.UPDATED_AT.desc())
                .fetch(JooqReviewRepository::mapUserRating);
    }

    @Override
    public void upsertUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId, Rating rating, Instant updatedAt) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(rating, "rating must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");

        BigDecimal existing = dsl.select(USER_MEDIA_RATINGS.RATING)
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(mediaId.value()))
                .forUpdate()
                .fetchOne(USER_MEDIA_RATINGS.RATING);

        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        BigDecimal deltaSum;
        int deltaCount;
        if (existing != null) {
            deltaSum = rating.value().subtract(existing);
            deltaCount = 0;
            dsl.update(USER_MEDIA_RATINGS)
                    .set(USER_MEDIA_RATINGS.RATING, rating.value())
                    .set(USER_MEDIA_RATINGS.UPDATED_AT, ts)
                    .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                    .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(mediaId.value()))
                    .execute();
        } else {
            deltaSum = rating.value();
            deltaCount = 1;
            dsl.insertInto(USER_MEDIA_RATINGS)
                    .set(USER_MEDIA_RATINGS.USER_ID, userId.value())
                    .set(USER_MEDIA_RATINGS.MEDIA_ID, mediaId.value())
                    .set(USER_MEDIA_RATINGS.RATING, rating.value())
                    .set(USER_MEDIA_RATINGS.UPDATED_AT, ts)
                    .execute();
        }

        if (deltaSum.compareTo(BigDecimal.ZERO) != 0 || deltaCount != 0) {
            dsl.update(MEDIA_ITEMS)
                    .set(MEDIA_ITEMS.APP_RATING_SUM, MEDIA_ITEMS.APP_RATING_SUM.plus(deltaSum))
                    .set(MEDIA_ITEMS.APP_RATING_COUNT, MEDIA_ITEMS.APP_RATING_COUNT.plus(deltaCount))
                    .where(MEDIA_ITEMS.ID.eq(mediaId.value()))
                    .execute();
        }
    }

    @Override
    public boolean deleteUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        BigDecimal existing = dsl.select(USER_MEDIA_RATINGS.RATING)
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(mediaId.value()))
                .forUpdate()
                .fetchOne(USER_MEDIA_RATINGS.RATING);

        if (existing == null) {
            return false;
        }

        dsl.deleteFrom(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(mediaId.value()))
                .execute();

        dsl.update(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.APP_RATING_SUM, MEDIA_ITEMS.APP_RATING_SUM.minus(existing))
                .set(MEDIA_ITEMS.APP_RATING_COUNT, MEDIA_ITEMS.APP_RATING_COUNT.minus(1))
                .where(MEDIA_ITEMS.ID.eq(mediaId.value()))
                .execute();
        return true;
    }

    @Override
    public void deleteAllByUserAndAdjustAggregates(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        List<Record2<UUID, BigDecimal>> ratings = dsl.select(USER_MEDIA_RATINGS.MEDIA_ID, USER_MEDIA_RATINGS.RATING)
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .forUpdate()
                .fetch();

        dsl.deleteFrom(USER_REVIEWS)
                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                .execute();

        dsl.deleteFrom(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .execute();

        for (Record2<UUID, BigDecimal> row : ratings) {
            UUID mediaId = row.value1();
            BigDecimal rating = row.value2();
            dsl.update(MEDIA_ITEMS)
                    .set(MEDIA_ITEMS.APP_RATING_SUM, MEDIA_ITEMS.APP_RATING_SUM.minus(rating))
                    .set(MEDIA_ITEMS.APP_RATING_COUNT, MEDIA_ITEMS.APP_RATING_COUNT.minus(1))
                    .where(MEDIA_ITEMS.ID.eq(mediaId))
                    .execute();
        }
    }

    private static Review mapReview(UserReviewsRecord record) {
        BigDecimal rawRating = record.getRating();
        return new Review(
                new ReviewId(record.getId()),
                new UserId(record.getUserId()),
                new MediaId(record.getMediaId()),
                rawRating == null ? null : new Rating(rawRating),
                ReviewText.ofNullable(record.getReviewText()),
                record.getWatchedAt(),
                record.getCreatedAt().toInstant(),
                record.getUpdatedAt().toInstant()
        );
    }

    private static UserMediaRating mapUserRating(UserMediaRatingsRecord record) {
        return new UserMediaRating(
                new UserId(record.getUserId()),
                new MediaId(record.getMediaId()),
                new Rating(record.getRating()),
                record.getUpdatedAt().toInstant()
        );
    }
}
