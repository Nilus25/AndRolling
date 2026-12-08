package com.imdbselector.domain;

import com.imdbselector.application.usecase.watchlist.FilterSignalRequirements;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.query.QueryParser;
import com.imdbselector.domain.valueobject.FeaturedWatchProviderRule;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.MonetizationType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.UserSubscription;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class F20CatalogMetadataAndSubscriptionFilterTest {

    @Test
    void parsesFeaturedWatchProviderRulesWithRegionScope() {
        FeaturedWatchProviderRule global = FeaturedWatchProviderRule.parse("Netflix []");
        FeaturedWatchProviderRule spainOnly = FeaturedWatchProviderRule.parse("Filmin [ES]");
        FeaturedWatchProviderRule bare = FeaturedWatchProviderRule.parse("Crunchyroll");

        assertThat(global.providerName()).isEqualTo("Netflix");
        assertThat(global.appliesToRegion("ES")).isTrue();
        assertThat(global.appliesToRegion("US")).isTrue();

        assertThat(spainOnly.providerName()).isEqualTo("Filmin");
        assertThat(spainOnly.appliesToRegion("ES")).isTrue();
        assertThat(spainOnly.appliesToRegion("US")).isFalse();

        assertThat(bare.appliesToRegion("JP")).isTrue();
    }

    @Test
    void filtersByCatalogMetadataSequelsAndAllMonetizationSubscriptions() {
        MediaItem standaloneMovie = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0081505"),
                694L,
                "The Shining",
                "The Shining",
                "Stanley Kubrick",
                new ReleaseYear(1980),
                Rating.of("8.4"),
                1100000,
                Rating.of("8.2"),
                17000,
                83,
                68,
                146,
                MediaType.MOVIE,
                null,
                "en",
                "US,GB",
                "R",
                "A family heads to an isolated hotel.",
                "https://www.imdb.com/title/tt0081505/",
                Set.of(Genre.HORROR, Genre.DRAMA),
                MetadataSource.TMDB,
                null,
                null,
                0,
                null,
                "A masterpiece of modern horror.",
                null,
                new BigDecimal("85.4"),
                null,
                "Won 0 Oscars.",
                FranchisePlacement.ofNullable(100L, 1),
                null,
                null
        );

        MediaItem sequelSeries = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0999999"),
                999L,
                "Sequel Show",
                null,
                "Someone",
                new ReleaseYear(2022),
                Rating.of("7.5"),
                5000,
                Rating.of("7.8"),
                1200,
                91,
                75,
                45,
                MediaType.TV_SERIES,
                null,
                "es",
                "ES",
                null,
                "Overview",
                "https://www.imdb.com/title/tt0999999/",
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null,
                null,
                0,
                null,
                null,
                null,
                new BigDecimal("42.0"),
                SeriesRun.ofNullable(3, 24, "Ended"),
                null,
                FranchisePlacement.ofNullable(100L, 2),
                null,
                null
        );

        FilterCriteria excludeSequels = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false, null, null, null,
                Set.of("US"), Set.of("R"), Set.of("en"), null, null, Set.of(),
                true, true, RegionCode.of("ES"), Set.of(UserSubscription.of(8, "ES"))
        );

        MediaFilterSignals rentOfferSignals = new MediaFilterSignals(
                Set.of("jack nicholson", "stanley kubrick"),
                Set.of("stanley kubrick"),
                Set.of("jack nicholson"),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of("warner bros"),
                Set.of("hotel"),
                Set.of("netflix"),
                List.of(new MatchedStreamingOffer(8, "Netflix", null, MonetizationType.RENT, RegionCode.of("ES")))
        );

        assertThat(standaloneMovie.matches(
                excludeSequels, false, false, false, ScoreSourcePreference.TMDB, rentOfferSignals)).isTrue();
        assertThat(sequelSeries.matches(
                excludeSequels, false, false, false, ScoreSourcePreference.TMDB, rentOfferSignals)).isFalse();

        FilterCriteria excludeSequelsOnly = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false, null, null, null,
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                true, false, null, Set.of()
        );
        assertThat(sequelSeries.matches(
                excludeSequelsOnly, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY)).isFalse();
        assertThat(sequelSeries.matches(
                excludeSequelsOnly, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY.withPreviousPartSeen(true)))
                .isTrue();

        FilterCriteria noSequelsQueryOnly = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false,
                "no_sequels", null, QueryParser.parse("no_sequels"),
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                false, false, null, Set.of()
        );
        assertThat(sequelSeries.matches(
                noSequelsQueryOnly, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY))
                .isFalse();
        assertThat(sequelSeries.matches(
                noSequelsQueryOnly, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY.withPreviousPartSeen(true)))
                .isTrue();

        FilterCriteria sequelTrueQuery = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false,
                "sequel", null, QueryParser.parse("sequel"),
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                false, false, null, Set.of()
        );
        assertThat(sequelSeries.matches(
                sequelTrueQuery, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY.withPreviousPartSeen(true)))
                .isTrue();

        FilterCriteria unratedEndedSeries = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false, null, null, null,
                Set.of("ES"), Set.of("Unrated"), Set.of("es"), 2, 4, Set.of("ended"),
                false, false, null, Set.of()
        );
        assertThat(sequelSeries.matches(
                unratedEndedSeries, false, false, false, ScoreSourcePreference.TMDB, MediaFilterSignals.EMPTY)).isTrue();
    }

    @Test
    void detectsZeroJoinsNeededWhenOnlyScalarFiltersAreActive() {
        FilterCriteria scalarOnly = new FilterCriteria(
                Rating.of("7.0"), null, null, null, null, null, null, null,
                Set.of(Genre.HORROR), Set.of(), List.of(), true, false,
                "rt >= 85 AND cert:Unrated AND no_sequels", null, null,
                Set.of("ES"), Set.of("Unrated"), Set.of("es"), 1, 3, Set.of("ended"),
                true, false, null, Set.of()
        );
        FilterSignalRequirements req = FilterSignalRequirements.from(scalarOnly);
        assertThat(req.anyRequired()).isFalse();

        FilterCriteria withPersonAndSub = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of("kubrick"), false, false,
                "subscriptions", null, QueryParser.parse("subscriptions"),
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                false, true, RegionCode.of("ES"), Set.of(UserSubscription.of(8, "US"))
        );
        FilterSignalRequirements activeReq = FilterSignalRequirements.from(withPersonAndSub);
        assertThat(activeReq.anyRequired()).isTrue();
        assertThat(activeReq.needPeople()).isTrue();
        assertThat(activeReq.needStudios()).isTrue();
        assertThat(activeReq.needTags()).isTrue();
        assertThat(activeReq.needSubscriptionOffers()).isTrue();
    }
}
