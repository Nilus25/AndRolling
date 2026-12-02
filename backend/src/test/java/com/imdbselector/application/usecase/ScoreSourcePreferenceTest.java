package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.selection.SelectionResult;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.infrastructure.adapter.in.http.dto.MediaItemResponse;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.infrastructure.config.CatalogSettings;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoreSourcePreferenceTest {

    @Test
    void parsesScoreSourcePreferenceAndRejectsInvalidValues() {
        assertThat(ScoreSourcePreference.fromString("tmdb")).isEqualTo(ScoreSourcePreference.TMDB);
        assertThat(ScoreSourcePreference.fromString("  OMDB ")).isEqualTo(ScoreSourcePreference.OMDB);
        assertThatThrownBy(() -> ScoreSourcePreference.fromString("imdb"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ScoreSourcePreference.fromString(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void catalogSettingsDefaultsToTmdbAndValidatesExplicitEnv() {
        CatalogSettings defaults = CatalogSettings.fromEnv(Map.of());
        assertThat(defaults.scoreSource()).isEqualTo(ScoreSourcePreference.TMDB);

        CatalogSettings omdb = CatalogSettings.fromEnv(Map.of("CATALOG_SCORE_SOURCE", "omdb"));
        assertThat(omdb.scoreSource()).isEqualTo(ScoreSourcePreference.OMDB);

        assertThatThrownBy(() -> CatalogSettings.fromEnv(Map.of("CATALOG_SCORE_SOURCE", "invalid")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mediaItemFallsBackWhenPreferredSourceIsMissing() {
        MediaItem both = item("Both", Rating.of("8.8"), 900_000, Rating.of("8.1"), 25_000);
        MediaItem omdbOnly = item("OMDb Only", Rating.of("7.5"), 100_000, null, null);
        MediaItem tmdbOnly = item("TMDB Only", null, null, Rating.of("7.9"), 15_000);

        assertThat(both.rating(ScoreSourcePreference.TMDB)).isEqualTo(Rating.of("8.1"));
        assertThat(both.numVotes(ScoreSourcePreference.TMDB)).isEqualTo(25_000);
        assertThat(both.rating(ScoreSourcePreference.OMDB)).isEqualTo(Rating.of("8.8"));
        assertThat(both.numVotes(ScoreSourcePreference.OMDB)).isEqualTo(900_000);

        assertThat(omdbOnly.rating(ScoreSourcePreference.TMDB)).isEqualTo(Rating.of("7.5"));
        assertThat(omdbOnly.numVotes(ScoreSourcePreference.TMDB)).isEqualTo(100_000);

        assertThat(tmdbOnly.rating(ScoreSourcePreference.OMDB)).isEqualTo(Rating.of("7.9"));
        assertThat(tmdbOnly.numVotes(ScoreSourcePreference.OMDB)).isEqualTo(15_000);
    }

    @Test
    void watchlistSortingFilteringStatsAndSelectionRespectScoreSourcePreference() {
        User user = User.register("Nil", "hash");
        MediaItem enriched = item("Enriched", Rating.of("7.0"), 500_000, Rating.of("6.0"), 1_000);
        MediaItem tmdbFresh = item("TMDB Fresh", null, null, Rating.of("8.5"), 12_000);
        Watchlist watchlist = Watchlist.create(user.id(), "Main", List.of(enriched.id(), tmdbFresh.id()));

        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository(watchlist);
        InMemoryWatchlistSubscriptionRepository subscriptionRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository(List.of(enriched, tmdbFresh));
        InMemoryUserRepository userRepo = new InMemoryUserRepository(user);

        GetWatchlistItemsUseCase tmdbBrowse = new GetWatchlistItemsUseCase(
                watchlistRepo, subscriptionRepo, mediaRepo, userRepo, ScoreSourcePreference.TMDB);
        PagedWatchlistItems tmdbByVotes = tmdbBrowse.executePaged(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.VOTES, SortDirection.DESC, 0, 10);
        assertThat(tmdbByVotes.items()).extracting(v -> v.item().title())
                .containsExactly("TMDB Fresh", "Enriched");
        assertThat(tmdbByVotes.avgRating()).isEqualByComparingTo(new BigDecimal("7.3"));

        GetWatchlistItemsUseCase omdbBrowse = new GetWatchlistItemsUseCase(
                watchlistRepo, subscriptionRepo, mediaRepo, userRepo, ScoreSourcePreference.OMDB);
        PagedWatchlistItems omdbByVotes = omdbBrowse.executePaged(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.VOTES, SortDirection.DESC, 0, 10);
        assertThat(omdbByVotes.items()).extracting(v -> v.item().title())
                .containsExactly("Enriched", "TMDB Fresh");
        assertThat(omdbByVotes.avgRating()).isEqualByComparingTo(new BigDecimal("7.8"));

        SelectRandomMediaUseCase tmdbSelect = new SelectRandomMediaUseCase(
                watchlistRepo,
                subscriptionRepo,
                mediaRepo,
                userRepo,
                new NoopTransactionPort(),
                new CinemaRoulette(new Random(42)),
                Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC),
                ScoreSourcePreference.TMDB
        );
        FilterCriteria queryFilter = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false,
                "votes >= 5000 AND rating >= 8.0", null, null);
        SelectionResult picked = tmdbSelect.executeWithReel(watchlist.id(), user.id(), queryFilter);
        assertThat(picked.picked().title()).isEqualTo("TMDB Fresh");
    }

    @Test
    void responseDtoAndCsvWriterReflectScoreSourcePreference() {
        MediaItem both = item("Both", Rating.of("8.8"), 900_000, Rating.of("8.1"), 25_000);

        MediaItemResponse tmdbDto = MediaItemResponse.from(both, ScoreSourcePreference.TMDB);
        assertThat(tmdbDto.rating()).isEqualByComparingTo(new BigDecimal("8.1"));
        assertThat(tmdbDto.numVotes()).isEqualTo(25_000);
        assertThat(tmdbDto.imdbRating()).isEqualByComparingTo(new BigDecimal("8.8"));
        assertThat(tmdbDto.tmdbRating()).isEqualByComparingTo(new BigDecimal("8.1"));

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter tmdbWriter = new OpenCsvWatchlistWriter(fixedClock, ScoreSourcePreference.TMDB);
        String csv = new String(tmdbWriter.write(List.of(both)), StandardCharsets.UTF_8);
        assertThat(csv).contains(",8.1,").contains(",25000,");
    }

    private static MediaItem item(
            String title,
            Rating imdbRating,
            Integer imdbVotes,
            Rating tmdbRating,
            Integer tmdbVotes
    ) {
        return new MediaItem(
                MediaId.random(),
                new ImdbId("tt" + String.format("%07d", Math.abs(title.hashCode()) % 9_000_000 + 1)),
                100L + (Math.abs(title.hashCode()) % 10_000L),
                title,
                null,
                "Director",
                new ReleaseYear(2020),
                imdbRating,
                imdbVotes,
                tmdbRating,
                tmdbVotes,
                null,
                null,
                120,
                MediaType.MOVIE,
                null,
                "en",
                "Overview",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );
    }
}
