package com.imdbselector.infrastructure.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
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
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioId;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MediaHttpApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    @Test
    void servesPublicDetailsForGuestUserStateForSignedInUserAndValidatesInputs() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        MediaId mediaId = MediaId.random();
        MediaDetails details = sampleDetails(mediaId);
        CatalogEnrichmentReadPort readPort = (id, region) ->
                id.equals(mediaId) ? Optional.of(details) : Optional.empty();
        ReviewRepository reviewRepo = new EmptyReviewRepository();

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                new GetUserDetailsUseCase(userRepo, mediaRepo),
                authContext
        ).registerRoutes(app);
        new MediaController(
                new GetMediaDetailsUseCase(readPort, userRepo, reviewRepo, RegionCode.of("ES")),
                authContext,
                ScoreSourcePreference.TMDB
        ).registerRoutes(app);

        app.start(0);
        try {
            String baseUrl = "http://localhost:" + app.port();
            HttpClient guestClient = HttpClient.newHttpClient();

            HttpResponse<String> guestRes = guestClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/" + mediaId.value() + "/details"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(guestRes.statusCode()).isEqualTo(200);
            JsonNode guestJson = MAPPER.readTree(guestRes.body());
            assertThat(guestJson.path("item").path("title").asText()).isEqualTo("Blade Runner 2049");
            assertThat(guestJson.path("tagline").asText()).isEqualTo("More human than human.");
            assertThat(guestJson.path("trailerYoutubeKey").asText()).isEqualTo("gCcx85zbxz4");
            assertThat(guestJson.path("franchise").path("name").asText()).isEqualTo("Blade Runner Collection");
            assertThat(guestJson.path("cast").get(0).path("name").asText()).isEqualTo("Ryan Gosling");
            assertThat(guestJson.path("availability").path("offers").get(0).path("name").asText())
                    .isEqualTo("Netflix");
            assertThat(guestJson.path("userState").isNull()).isTrue();

            HttpResponse<String> badUuidRes = guestClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/not-a-uuid/details"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(badUuidRes.statusCode()).isEqualTo(400);

            HttpResponse<String> badRegionRes = guestClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/" + mediaId.value() + "/details?region=INVALID"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(badRegionRes.statusCode()).isEqualTo(400);

            HttpResponse<String> missingRes = guestClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/" + MediaId.random().value() + "/details"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(missingRes.statusCode()).isEqualTo(404);

            HttpClient authClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpResponse<String> registerRes = authClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/register"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(
                                    "{\"username\":\"viewer_test\",\"password\":\"StrongPass123!\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(registerRes.statusCode()).isEqualTo(201);
            UserId userId = UserId.fromString(MAPPER.readTree(registerRes.body()).path("id").asText());
            userRepo.addSeenMedia(userId, mediaId, NOW);

            HttpResponse<String> authRes = authClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/" + mediaId.value() + "/details?region=US"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(authRes.statusCode()).isEqualTo(200);
            assertThat(authRes.headers().firstValue("Cache-Control")).contains("no-store");
            JsonNode authJson = MAPPER.readTree(authRes.body());
            assertThat(authJson.path("userState").path("seen").asBoolean()).isTrue();
            assertThat(authJson.path("userState").path("inProgress").asBoolean()).isFalse();
        } finally {
            app.stop();
        }
    }

    private static MediaDetails sampleDetails(MediaId mediaId) {
        MediaItem item = new MediaItem(
                mediaId,
                new ImdbId("tt1856101"),
                335984L,
                "Blade Runner 2049",
                null,
                "Denis Villeneuve",
                new ReleaseYear(2017),
                Rating.of(8.0),
                680_000,
                Rating.of(7.6),
                13_500,
                88,
                81,
                164,
                MediaType.MOVIE,
                "/poster.jpg",
                "en",
                "US",
                "R",
                "Young Blade Runner K's discovery of a long-buried secret.",
                "https://www.imdb.com/title/tt1856101/",
                Set.of(Genre.SCI_FI),
                MetadataSource.COMPOSITE,
                NOW,
                null,
                0,
                "/backdrop.jpg",
                "More human than human.",
                YoutubeTrailerKey.ofNullable("gCcx85zbxz4"),
                new BigDecimal("95.4"),
                null,
                "Won 2 Oscars.",
                new FranchisePlacement(422837L, 2),
                NOW,
                NOW.plusSeconds(86400)
        );
        return new MediaDetails(
                item,
                new Franchise(422837L, "Blade Runner Collection", "/br.jpg", 2, NOW, NOW.plusSeconds(86400)),
                List.of(new CastMember(new Person(PersonId.random(), 30614L, "Ryan Gosling", "/rg.jpg"), (short) 0)),
                List.of(new CrewMember(new Person(PersonId.random(), 137427L, "Denis Villeneuve", null), CrewJob.DIRECTOR)),
                List.of(new Studio(StudioId.random(), 12L, StudioKind.PRODUCTION, "Alcon Entertainment", null)),
                new RegionalAvailability(
                        RegionCode.of("ES"),
                        "https://www.justwatch.com/es/pelicula/blade-runner-2049",
                        List.of(new StreamingOffer(new StreamingService(8, "Netflix", "/nf.png"), OfferType.SUBSCRIPTION)),
                        NOW,
                        NOW.plusSeconds(86400)
                ),
                List.of()
        );
    }

    private static final class EmptyReviewRepository implements ReviewRepository {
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
            return List.of();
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
            return Optional.empty();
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
        public void upsertUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId, Rating rating, Instant updatedAt) {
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
