package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CrewJob;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.OfferType;
import com.imdbselector.domain.valueobject.PersonId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioId;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class GetMediaDetailsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    @Test
    void returnsPublicDetailsWithNullUserRelationForGuest() {
        MediaId mediaId = MediaId.random();
        MediaDetails details = sampleDetails(mediaId);
        CatalogEnrichmentReadPort readPort = (id, region) ->
                id.equals(mediaId) && "ES".equals(region.value()) ? Optional.of(details) : Optional.empty();
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        AtomicInteger reviewCalls = new AtomicInteger();
        ReviewRepository reviewRepo = new StubReviewRepository(null, List.of(), reviewCalls);

        GetMediaDetailsUseCase useCase = new GetMediaDetailsUseCase(
                readPort, userRepo, reviewRepo, RegionCode.of("ES"));

        Optional<MediaDetailsView> result = useCase.execute(null, mediaId, null);

        assertThat(result).isPresent();
        assertThat(result.get().details()).isEqualTo(details);
        assertThat(result.get().userRelation()).isNull();
        assertThat(reviewCalls.get()).isZero();
    }

    @Test
    void returnsUserRelationAndUsesRequestedRegionForSignedInUser() {
        MediaId mediaId = MediaId.random();
        User user = User.register("cinephile", "hash", NOW);
        UserId userId = user.id();
        user.markAsSeen(mediaId);

        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        userRepo.save(user);

        ReviewRepository reviewRepo = new StubReviewRepository(
                new UserMediaRating(userId, mediaId, Rating.of(9.0), NOW),
                List.of(Review.create(
                        userId, mediaId, Rating.of(9.0), ReviewText.ofNullable("Masterpiece"),
                        LocalDate.of(2026, 12, 1), NOW)),
                new AtomicInteger()
        );

        MediaDetails details = sampleDetails(mediaId);
        CatalogEnrichmentReadPort readPort = (id, region) ->
                id.equals(mediaId) && "US".equals(region.value()) ? Optional.of(details) : Optional.empty();

        GetMediaDetailsUseCase useCase = new GetMediaDetailsUseCase(
                readPort, userRepo, reviewRepo, RegionCode.of("ES"));

        Optional<MediaDetailsView> result = useCase.execute(userId, mediaId, RegionCode.of("US"));

        assertThat(result).isPresent();
        MediaDetailsView.UserMediaRelation relation = result.get().userRelation();
        assertThat(relation).isNotNull();
        assertThat(relation.seen()).isTrue();
        assertThat(relation.inProgress()).isFalse();
        assertThat(relation.userRating()).isEqualByComparingTo("9.0");
        assertThat(relation.lastWatchedAt()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void returnsEmptyWhenMediaDoesNotExist() {
        MediaId missingId = MediaId.random();
        CatalogEnrichmentReadPort readPort = (id, region) -> Optional.empty();
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        ReviewRepository reviewRepo = new StubReviewRepository(null, List.of(), new AtomicInteger());

        GetMediaDetailsUseCase useCase = new GetMediaDetailsUseCase(
                readPort, userRepo, reviewRepo, RegionCode.of("ES"));

        assertThat(useCase.execute(null, missingId, null)).isEmpty();
    }

    private static MediaDetails sampleDetails(MediaId mediaId) {
        MediaItem item = new MediaItem(
                mediaId,
                new ImdbId("tt0111161"),
                278L,
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                Rating.of(9.3),
                2_900_000,
                Rating.of(8.7),
                27_000,
                91,
                82,
                142,
                MediaType.MOVIE,
                "/poster.jpg",
                "en",
                "US",
                "R",
                "Two imprisoned men bond over a number of years.",
                "https://www.imdb.com/title/tt0111161/",
                Set.of(Genre.DRAMA),
                MetadataSource.COMPOSITE,
                NOW,
                new BigDecimal("9.10"),
                12,
                "/backdrop.jpg",
                "Fear can hold you prisoner. Hope can set you free.",
                YoutubeTrailerKey.ofNullable("NmzuHjWmXOc"),
                new BigDecimal("140.5"),
                new SeriesRun(null, null, null),
                "Nominated for 7 Oscars.",
                new FranchisePlacement(99L, 1),
                NOW,
                NOW.plusSeconds(86400)
        );
        return new MediaDetails(
                item,
                new Franchise(99L, "Test Collection", "/col.jpg", 2, NOW, NOW.plusSeconds(86400)),
                List.of(new CastMember(new Person(PersonId.random(), 504L, "Tim Robbins", "/tim.jpg"), (short) 0)),
                List.of(new CrewMember(new Person(PersonId.random(), 4027L, "Frank Darabont", null), CrewJob.DIRECTOR)),
                List.of(new Studio(StudioId.random(), 97L, StudioKind.PRODUCTION, "Castle Rock", "/cr.png")),
                new RegionalAvailability(
                        RegionCode.of("ES"),
                        "https://www.justwatch.com/es/pelicula/cadena-perpetua",
                        List.of(new StreamingOffer(new StreamingService(8, "Netflix", "/nf.png"), OfferType.SUBSCRIPTION)),
                        NOW,
                        NOW.plusSeconds(86400)
                ),
                List.of()
        );
    }

    private static final class StubReviewRepository implements ReviewRepository {
        private final UserMediaRating rating;
        private final List<Review> reviews;
        private final AtomicInteger calls;

        private StubReviewRepository(UserMediaRating rating, List<Review> reviews, AtomicInteger calls) {
            this.rating = rating;
            this.reviews = reviews;
            this.calls = calls;
        }

        @Override
        public Review saveReview(Review review) {
            return review;
        }

        @Override
        public Optional<Review> findReviewByIdAndUser(ReviewId reviewId, UserId userId) {
            return Optional.empty();
        }

        @Override
        public List<Review> findReviewsByUserAndMedia(UserId userId, MediaId mediaId) {
            calls.incrementAndGet();
            return reviews;
        }

        @Override
        public List<Review> findReviewsByUser(UserId userId, int limit, int offset) {
            return List.of();
        }

        @Override
        public void updateReview(Review review) {
        }

        @Override
        public void deleteReview(ReviewId reviewId, UserId userId) {
        }

        @Override
        public Optional<Review> findLatestRatedReview(UserId userId, MediaId mediaId) {
            return Optional.empty();
        }

        @Override
        public Optional<UserMediaRating> findUserRating(UserId userId, MediaId mediaId) {
            calls.incrementAndGet();
            return Optional.ofNullable(rating);
        }

        @Override
        public Map<MediaId, Rating> findUserRatingsByUser(UserId userId) {
            return Map.of();
        }

        @Override
        public Map<MediaId, LocalDate> findLastWatchedDatesByUser(UserId userId) {
            return Map.of();
        }

        @Override
        public List<UserMediaRating> findAllUserRatings(UserId userId) {
            return List.of();
        }

        @Override
        public void upsertUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId, Rating r, Instant updatedAt) {
        }

        @Override
        public boolean deleteUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId) {
            return false;
        }

        @Override
        public void deleteAllByUserAndAdjustAggregates(UserId userId) {
        }
    }
}
