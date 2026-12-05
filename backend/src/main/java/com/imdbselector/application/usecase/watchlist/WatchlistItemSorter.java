package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

final class WatchlistItemSorter {
    private WatchlistItemSorter() {
    }

    static List<WatchlistItemView> sort(
            List<WatchlistItemView> views,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        return sort(views, sortBy, sortDirection, ScoreSourcePreference.OMDB);
    }

    static List<WatchlistItemView> sort(
            List<WatchlistItemView> views,
            SortBy sortBy,
            SortDirection sortDirection,
            ScoreSourcePreference scoreSourcePreference
    ) {
        SortBy effectiveSort = sortBy == null ? SortBy.DEFAULT : sortBy;
        if (effectiveSort == SortBy.DEFAULT) {
            return views;
        }
        SortDirection effectiveDir = sortDirection == null ? defaultDirection(effectiveSort) : sortDirection;
        ScoreSourcePreference effectivePreference =
                scoreSourcePreference == null ? ScoreSourcePreference.OMDB : scoreSourcePreference;
        Comparator<WatchlistItemView> comparator = buildComparator(effectiveSort, effectiveDir, effectivePreference);
        return views.stream().sorted(comparator).toList();
    }

    private static SortDirection defaultDirection(SortBy sortBy) {
        return switch (sortBy) {
            case TITLE -> SortDirection.ASC;
            case DEFAULT, RATING, YEAR, RUNTIME, VOTES, UNSEEN, STARTED, MY_RATING, WATCHED_AT, APP_RATING,
                    POPULARITY, RT_SCORE, MC_SCORE, IMDB_RATING, TMDB_RATING -> SortDirection.DESC;
        };
    }

    private static Comparator<WatchlistItemView> buildComparator(
            SortBy sortBy,
            SortDirection direction,
            ScoreSourcePreference preference
    ) {
        Comparator<WatchlistItemView> tieBreaker = Comparator.comparing(
                v -> v.item().title(), String.CASE_INSENSITIVE_ORDER);

        Comparator<WatchlistItemView> primary = switch (sortBy) {
            case DEFAULT -> (a, b) -> 0;
            case RATING -> Comparator.comparing(
                    v -> v.item().rating(preference) == null ? null : v.item().rating(preference).value(),
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
            case YEAR -> Comparator.comparing(
                    v -> v.item().releaseYear() == null ? null : v.item().releaseYear().value(),
                    nullsLastComparator(Integer::compareTo, direction)
            );
            case RUNTIME -> Comparator.comparing(
                    v -> v.item().runtimeMinutes(),
                    nullsLastComparator(Integer::compareTo, direction)
            );
            case VOTES -> Comparator.comparing(
                    v -> v.item().numVotes(preference),
                    nullsLastComparator(Integer::compareTo, direction)
            );
            case TITLE -> direction == SortDirection.ASC
                    ? Comparator.comparing(v -> v.item().title(), String.CASE_INSENSITIVE_ORDER)
                    : Comparator.comparing(v -> v.item().title(), String.CASE_INSENSITIVE_ORDER.reversed());
            case UNSEEN -> direction == SortDirection.DESC
                    ? Comparator.comparing(WatchlistItemView::seen)
                    : Comparator.comparing(WatchlistItemView::seen).reversed();
            case STARTED -> direction == SortDirection.DESC
                    ? Comparator.comparing(WatchlistItemView::inProgress).reversed()
                    : Comparator.comparing(WatchlistItemView::inProgress);
            case MY_RATING -> Comparator.comparing(
                    WatchlistItemView::userRating,
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
            case WATCHED_AT -> Comparator.comparing(
                    WatchlistItemView::lastWatchedAt,
                    nullsLastComparator(LocalDate::compareTo, direction)
            );
            case APP_RATING -> Comparator.comparing(
                    v -> v.item().appRating(),
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
            case POPULARITY -> Comparator.comparing(
                    v -> v.item().popularity(),
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
            case RT_SCORE -> Comparator.comparing(
                    v -> v.item().rtCriticScore(),
                    nullsLastComparator(Integer::compareTo, direction)
            );
            case MC_SCORE -> Comparator.comparing(
                    v -> v.item().metacriticScore(),
                    nullsLastComparator(Integer::compareTo, direction)
            );
            case IMDB_RATING -> Comparator.comparing(
                    v -> v.item().imdbRating() == null ? null : v.item().imdbRating().value(),
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
            case TMDB_RATING -> Comparator.comparing(
                    v -> v.item().tmdbRating() == null ? null : v.item().tmdbRating().value(),
                    nullsLastComparator(BigDecimal::compareTo, direction)
            );
        };
        return primary.thenComparing(tieBreaker);
    }

    private static <T> Comparator<T> nullsLastComparator(Comparator<T> natural, SortDirection direction) {
        Comparator<T> ordered = direction == SortDirection.ASC ? natural : natural.reversed();
        return Comparator.nullsLast(ordered);
    }
}
