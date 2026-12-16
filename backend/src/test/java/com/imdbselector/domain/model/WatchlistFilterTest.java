package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistFilterTest {

    private final MediaItem inception = MediaItem.builder(MediaId.random(), "Inception", MediaType.MOVIE)
            .imdbId(new ImdbId("tt1375666"))
            .director("Christopher Nolan")
            .releaseYear(new ReleaseYear(2010))
            .imdbRating(Rating.of(8.8))
            .genres(Set.of(Genre.ACTION, Genre.SCI_FI))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem dark = MediaItem.builder(MediaId.random(), "Dark", MediaType.TV_SERIES)
            .imdbId(new ImdbId("tt5753856"))
            .director("Baran bo Odar")
            .releaseYear(new ReleaseYear(2017))
            .imdbRating(Rating.of(8.7))
            .genres(Set.of(Genre.DRAMA, Genre.SCI_FI, Genre.MYSTERY))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem unratedShort = MediaItem.builder(MediaId.random(), "Unrated Experiment", MediaType.SHORT)
            .imdbId(new ImdbId("tt0000001"))
            .releaseYear(null)
            .genres(Set.of(Genre.DRAMA))
            .source(MetadataSource.CSV)
            .build();

    @Test
    void filtersByGenreTypeYearRatingAndKeyword() {
        FilterCriteria criteria = FilterCriteria.builder()
                .minRating(Rating.of(8.5))
                .maxRating(Rating.of(9.0))
                .minYear(new ReleaseYear(2005))
                .maxYear(new ReleaseYear(2015))
                .genres(Set.of(Genre.SCI_FI))
                .mediaTypes(Set.of(MediaType.MOVIE))
                .keywords(List.of("nolan"))
                .build();

        List<MediaItem> result = Watchlist.filterItems(
                List.of(inception, dark, unratedShort),
                criteria, Set.of(), Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of());

        assertThat(result).containsExactly(inception);
    }

    @Test
    void excludesUnratedItemsOnlyWhenRatingFilterIsSet() {
        List<MediaItem> all = Watchlist.filterItems(
                List.of(inception, unratedShort),
                FilterCriteria.unfiltered(), Set.of(), Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of());
        assertThat(all).containsExactly(inception, unratedShort);

        List<MediaItem> ratedOnly = Watchlist.filterItems(
                List.of(inception, unratedShort),
                FilterCriteria.builder().minRating(Rating.of(0.0)).build(),
                Set.of(), Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of());
        assertThat(ratedOnly).containsExactly(inception);
    }

    @Test
    void excludesSeenItemsInsideDomainMatches() {
        List<MediaItem> unseen = Watchlist.filterItems(
                List.of(inception, dark),
                FilterCriteria.builder().excludeSeen(true).build(),
                Set.of(inception.id()), Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of());
        assertThat(unseen).containsExactly(dark);
    }

    @Test
    void resolvesScoreAndVotesPolymorphicallyAcrossPreferences() {
        MediaItem multiScored = MediaItem.builder(MediaId.random(), "Multi Scored", MediaType.MOVIE)
                .imdbRating(Rating.of("7.5"))
                .imdbVotes(1_000)
                .tmdbRating(Rating.of("8.2"))
                .tmdbVotes(2_000)
                .appRating(new BigDecimal("9.1"))
                .appRatingCount(50)
                .source(MetadataSource.COMPOSITE)
                .build();

        assertThat(ScoreSourcePreference.OMDB.resolveRating(multiScored)).isEqualTo(Rating.of("7.5"));
        assertThat(ScoreSourcePreference.OMDB.resolveVotes(multiScored)).isEqualTo(1_000);
        assertThat(ScoreSourcePreference.TMDB.resolveRating(multiScored)).isEqualTo(Rating.of("8.2"));
        assertThat(ScoreSourcePreference.TMDB.resolveVotes(multiScored)).isEqualTo(2_000);
        assertThat(ScoreSourcePreference.ANDROLLING.resolveRating(multiScored)).isEqualTo(Rating.of("9.10"));
        assertThat(ScoreSourcePreference.ANDROLLING.resolveVotes(multiScored)).isEqualTo(50);
    }

    @Test
    void enforcesWatchlistOwnershipOfficialDeletedAndVisibilityInvariants() {
        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        UserId owner = UserId.random();
        Watchlist list = Watchlist.create(owner, "Personal", List.of(inception.id()), now);

        list.changeVisibility(WatchlistVisibility.FRIENDS, "ignored-code", now.plusSeconds(1));
        assertThat(list.visibility()).isEqualTo(WatchlistVisibility.FRIENDS);
        assertThat(list.shareCode()).isNull();
        list.changeVisibility(WatchlistVisibility.PUBLIC, "share1234", now.plusSeconds(2));
        assertThat(list.shareCode()).isEqualTo("share1234");
        list.changeVisibility(WatchlistVisibility.PRIVATE, "ignored-code", now.plusSeconds(3));
        assertThat(list.shareCode()).isNull();

        list.softDelete(now.plusSeconds(4));
        assertThatThrownBy(() -> list.addItem(dark.id(), now.plusSeconds(5)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> list.rename("Blocked", now.plusSeconds(6)))
                .isInstanceOf(IllegalStateException.class);

        Watchlist official = Watchlist.createOfficial(owner, "Official", List.of(inception.id()), now);
        assertThatThrownBy(() -> official.addItem(dark.id(), now.plusSeconds(7)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> official.rename("User Rename", now.plusSeconds(8)))
                .isInstanceOf(ForbiddenException.class);
        official.renameOfficial("Admin Rename", now.plusSeconds(9));
        assertThat(official.name()).isEqualTo("Admin Rename");
    }
}
