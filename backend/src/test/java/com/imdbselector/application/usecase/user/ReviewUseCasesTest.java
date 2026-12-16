package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewUseCasesTest {
    private static final Instant FIXED_NOW = Instant.parse("2026-12-04T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void createUpdateLatestOnlyAndDeleteWithFallbackWorkCorrectly() {
        User user = User.register("alice", "hash", FIXED_NOW);
        UserId userId = user.id();
        MediaId mediaId = MediaId.random();
        MediaItem media = MediaItem.builder(mediaId, "Shawshank", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of(9.3))
                .source(MetadataSource.CSV)
                .build();

        StubUserRepository userRepo = new StubUserRepository(user);
        StubMediaItemRepository mediaRepo = new StubMediaItemRepository(media);
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        TransactionPort tx = new DirectTransactionPort();

        CreateReviewUseCase create = new CreateReviewUseCase(reviewRepo, userRepo, mediaRepo, tx, FIXED_CLOCK);
        UpdateReviewUseCase update = new UpdateReviewUseCase(reviewRepo, tx, FIXED_CLOCK);
        DeleteReviewUseCase delete = new DeleteReviewUseCase(reviewRepo, tx, FIXED_CLOCK);
        DeleteUserRatingUseCase deleteRating = new DeleteUserRatingUseCase(reviewRepo, tx);

        Review first = create.execute(userId, mediaId, new BigDecimal("7.5"), "First watch", LocalDate.of(2026, 1, 10));
        assertTrue(userRepo.seenAdded);
        assertEquals(new BigDecimal("7.5"), reviewRepo.findUserRating(userId, mediaId).orElseThrow().rating().value());

        Review second = create.execute(userId, mediaId, new BigDecimal("9.0"), "Rewatch", LocalDate.of(2026, 6, 15));
        assertEquals(new BigDecimal("9.0"), reviewRepo.findUserRating(userId, mediaId).orElseThrow().rating().value());

        assertThrows(
                UnprocessableEntityException.class,
                () -> update.execute(userId, first.id(), new BigDecimal("8.0"), "Edited old", null)
        );

        Review updatedSecond = update.execute(userId, second.id(), new BigDecimal("9.5"), "Edited latest", LocalDate.of(2026, 6, 15));
        assertEquals(new BigDecimal("9.5"), updatedSecond.rating().value());
        assertEquals(new BigDecimal("9.5"), reviewRepo.findUserRating(userId, mediaId).orElseThrow().rating().value());

        delete.execute(userId, second.id());
        assertEquals(new BigDecimal("7.5"), reviewRepo.findUserRating(userId, mediaId).orElseThrow().rating().value());

        assertTrue(deleteRating.execute(userId, mediaId));
        assertTrue(reviewRepo.findUserRating(userId, mediaId).isEmpty());

        Review unknownDate = create.execute(userId, mediaId, null, "No date review", null);
        assertEquals("No date review", unknownDate.reviewText().value());
        assertThrows(
                IllegalArgumentException.class,
                () -> create.execute(userId, mediaId, null, "   ", LocalDate.of(2026, 12, 4))
        );
    }

    private static final class DirectTransactionPort implements TransactionPort {
        @Override
        public <T> T inTransaction(Supplier<T> action) {
            return action.get();
        }

        @Override
        public void inTransaction(Runnable action) {
            action.run();
        }
    }

    private static final class StubUserRepository implements UserRepository {
        private final User user;
        private boolean seenAdded;

        private StubUserRepository(User user) {
            this.user = user;
        }

        @Override
        public Map<UserId, String> findNamesByIds(Set<UserId> ids) {
            return Map.of();
        }

        @Override
        public List<AdminUserSummary> findAllAdminSummaries() {
            return List.of();
        }

        @Override
        public long countByRole(UserRole role) {
            return 0;
        }

        @Override
        public Optional<User> findById(UserId id) {
            return user.id().equals(id) ? Optional.of(user) : Optional.empty();
        }

        @Override
        public Optional<User> findByName(String name) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByNameIgnoreCase(String name) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByFriendCode(com.imdbselector.domain.valueobject.FriendCode friendCode) {
            return Optional.empty();
        }

        @Override
        public void updateFriendCode(UserId userId, com.imdbselector.domain.valueobject.FriendCode friendCode) {
        }

        @Override
        public Optional<Integer> findTokenVersionById(UserId id) {
            return Optional.of(0);
        }

        @Override
        public User save(User u) {
            return u;
        }

        @Override
        public void updateRole(UserId userId, UserRole role) {
        }

        @Override
        public void addSeenMedia(UserId id, MediaId mediaId, Instant seenAt) {
            seenAdded = true;
        }

        @Override
        public void removeSeenMedia(UserId id, MediaId mediaId) {
        }

        @Override
        public void addInProgressMedia(UserId userId, MediaId mediaId, Instant updatedAt) {
        }

        @Override
        public void removeInProgressMedia(UserId userId, MediaId mediaId) {
        }

        @Override
        public Optional<ProgressStatus> findMediaProgress(UserId userId, MediaId mediaId) {
            return Optional.empty();
        }

        @Override
        public void updateLastGenerated(UserId id, MediaId mediaId, Instant at) {
        }

        @Override
        public void updateQueryFlavor(UserId id, QueryFlavor flavor) {
        }

        @Override
        public int updatePasswordHashAndIncrementTokenVersion(UserId userId, String passwordHash) {
            return 1;
        }

        @Override
        public void incrementTokenVersion(UserId id) {
        }

        @Override
        public void deleteById(UserId id) {
        }
    }

    private static final class StubMediaItemRepository implements MediaItemRepository {
        private final MediaItem item;

        private StubMediaItemRepository(MediaItem item) {
            this.item = item;
        }

        @Override
        public Optional<MediaItem> findById(MediaId id) {
            return item.id().equals(id) ? Optional.of(item) : Optional.empty();
        }

        @Override
        public List<MediaItem> findByIds(Collection<MediaId> ids) {
            return List.of(item);
        }

        @Override
        public Optional<MediaItem> findByImdbId(ImdbId imdbId) {
            return Optional.empty();
        }

        @Override
        public List<MediaItem> findByImdbIds(Collection<ImdbId> imdbIds) {
            return List.of();
        }

        @Override
        public Optional<MediaItem> findByTmdbId(long tmdbId) {
            return Optional.empty();
        }

        @Override
        public List<MediaItem> findByTmdbIds(Collection<Long> tmdbIds) {
            return List.of();
        }

        @Override
        public void insertMissing(List<MediaItem> items) {
        }

        @Override
        public void upsertAuthoritative(List<MediaItem> items) {
        }

        @Override
        public List<Genre> findDistinctGenres() {
            return List.of();
        }

        @Override
        public List<MediaType> findDistinctMediaTypes() {
            return List.of();
        }

        @Override
        public Optional<Integer> findMinReleaseYear() {
            return Optional.empty();
        }

        @Override
        public List<MediaItem> findItemsNeedingTmdbBackfill(int limit) {
            return List.of();
        }

        @Override
        public List<MediaItem> findItemsNeedingOmdbEnrichment(int limit) {
            return List.of();
        }

        @Override
        public long countAll() {
            return 1;
        }
    }

    private static final class InMemoryReviewRepository implements ReviewRepository {
        private final Map<ReviewId, Review> reviews = new HashMap<>();
        private final Map<String, UserMediaRating> ratings = new HashMap<>();

        private static String key(UserId u, MediaId m) {
            return u.value() + ":" + m.value();
        }

        @Override
        public Review saveReview(Review review) {
            reviews.put(review.id(), review);
            return review;
        }

        @Override
        public Optional<Review> findReviewByIdAndUser(ReviewId reviewId, UserId userId) {
            Review r = reviews.get(reviewId);
            return (r != null && r.userId().equals(userId)) ? Optional.of(r) : Optional.empty();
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
            return Map.of();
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
}
