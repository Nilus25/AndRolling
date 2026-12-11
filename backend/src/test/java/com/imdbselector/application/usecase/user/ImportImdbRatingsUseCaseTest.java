package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ImportImdbRatingsUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-10T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void previewsAndImportsRatingsWithTitleYearFallbackEnrichmentAndIdempotency() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();

        User user = User.register("alice", "hash", T0);
        userRepo.save(user);

        MediaItem existingMatrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).originalTitle("The Matrix")
                .director("Wachowski").releaseYear(new ReleaseYear(1999))
                .imdbRating(Rating.of("8.7")).imdbVotes(2_000_000)
                .tmdbRating(Rating.of("8.2")).tmdbVotes(25_000).runtimeMinutes(136)
                .originalLanguage("en").originCountry("US").rated("R")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(existingMatrix));
        reviewRepo.upsertUserRatingAndAdjustAggregate(user.id(), existingMatrix.id(), Rating.of("7.0"), T0);

        MediaItem fallbackDiscovered = MediaItem.builder(MediaId.random(), "The Dark Knight", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0468569")).tmdbId(155L).originalTitle("The Dark Knight")
                .director("Christopher Nolan").releaseYear(new ReleaseYear(2008))
                .imdbRating(Rating.of("9.0")).imdbVotes(2_800_000)
                .tmdbRating(Rating.of("8.5")).tmdbVotes(32_000).runtimeMinutes(152)
                .originalLanguage("en").originCountry("US").rated("PG-13")
                .genres(Set.of(Genre.ACTION)).source(MetadataSource.TMDB).build();

        Map<MediaId, CatalogEnrichment> savedEnrichments = new HashMap<>();
        CatalogEnrichmentRepositoryPort enrichmentRepo = new CatalogEnrichmentRepositoryPort() {
            @Override
            public void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment) {
                savedEnrichments.put(mediaId, enrichment);
            }

            @Override
            public void saveOmdbAwards(MediaId mediaId, String awardsText) {
            }

            @Override
            public Optional<Franchise> findFranchise(long tmdbCollectionId) {
                return Optional.empty();
            }

            @Override
            public void saveFranchise(Franchise franchise) {
            }
        };

        MediaCatalogLookupPort catalogLookup = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                return new LookupOutcome.NotFound();
            }

            @Override
            public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
                if ("The Dark Knight".equalsIgnoreCase(query)) {
                    return List.of(new CatalogSearchHit(
                            155L, MediaType.MOVIE, "The Dark Knight", "The Dark Knight", 2008, null, null, null, null));
                }
                return List.of();
            }

            @Override
            public LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
                if (tmdbId == 155L && mediaType == MediaType.MOVIE) {
                    return new LookupOutcome.Found(fallbackDiscovered, new CatalogEnrichment(
                            null, "Why so serious?", null, null, null, null, null, null,
                            List.of(), List.of(), List.of(), List.of(), List.of(), T0, T0
                    ));
                }
                return new LookupOutcome.NotFound();
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
                return Optional.empty();
            }
        };

        String csv = """
                Const,Your Rating,Date Rated,Title,Title Type,Year,Description
                tt0133093,9,2026-05-01,The Matrix,Movie,1999,Rewatched
                tt0468569,10,2026-05-02,The Dark Knight,Movie,2008,
                tt9990001,8,2026-05-03,Skipped Episode,tvEpisode,2020,
                """;

        ImportImdbRatingsUseCase useCase = new ImportImdbRatingsUseCase(
                userRepo,
                mediaRepo,
                reviewRepo,
                parser,
                catalogLookup,
                enrichmentRepo,
                new NoopTransactionPort(),
                FIXED_CLOCK
        );

        ImdbRatingsImportReport mergePreview = useCase.preview(
                user.id(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), false);
        assertThat(mergePreview.dryRun()).isTrue();
        assertThat(mergePreview.totalRows()).isEqualTo(3);
        assertThat(mergePreview.matchedInCatalog()).isEqualTo(1);
        assertThat(mergePreview.needsExternalLookup()).isEqualTo(1);
        assertThat(mergePreview.ratingsToAdd()).isEqualTo(0);
        assertThat(mergePreview.ratingsToUpdate()).isEqualTo(0);
        assertThat(mergePreview.skippedItems()).hasSize(1);

        ImdbRatingsImportReport mergeApplied = useCase.execute(
                user.id(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), false);
        assertThat(mergeApplied.dryRun()).isFalse();
        assertThat(mergeApplied.matchedInCatalog()).isEqualTo(1);
        assertThat(mergeApplied.newlyCatalogedCount()).isEqualTo(1);
        assertThat(mergeApplied.watchStatusToAdd()).isEqualTo(2);
        assertThat(mergeApplied.ratingsToAdd()).isEqualTo(1);
        assertThat(mergeApplied.ratingsToUpdate()).isEqualTo(0);
        assertThat(mergeApplied.reviewsToAdd()).isEqualTo(2);
        assertThat(savedEnrichments).containsKey(fallbackDiscovered.id());

        User savedUser = userRepo.findById(user.id()).orElseThrow();
        assertThat(savedUser.hasSeen(existingMatrix.id())).isTrue();
        assertThat(savedUser.hasSeen(fallbackDiscovered.id())).isTrue();
        assertThat(reviewRepo.findUserRating(user.id(), existingMatrix.id()).orElseThrow().rating().value())
                .isEqualByComparingTo(new BigDecimal("7.0"));
        assertThat(reviewRepo.findUserRating(user.id(), fallbackDiscovered.id()).orElseThrow().rating().value())
                .isEqualByComparingTo(new BigDecimal("10.0"));

        List<Review> reviews = reviewRepo.findReviewsByUser(user.id(), 20, 0);
        assertThat(reviews).hasSize(2);
        assertThat(reviews.get(0).watchedAt()).isEqualTo(LocalDate.of(2026, 5, 2));

        ImdbRatingsImportReport secondRun = useCase.execute(
                user.id(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), false);
        assertThat(secondRun.reviewsToAdd()).isEqualTo(0);
        assertThat(secondRun.reviewsSkippedAsDuplicate()).isEqualTo(2);

        ImdbRatingsImportReport overwriteRun = useCase.execute(
                user.id(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), true);
        assertThat(overwriteRun.ratingsToUpdate()).isEqualTo(1);
        assertThat(reviewRepo.findUserRating(user.id(), existingMatrix.id()).orElseThrow().rating().value())
                .isEqualByComparingTo(new BigDecimal("9.0"));
    }
}
