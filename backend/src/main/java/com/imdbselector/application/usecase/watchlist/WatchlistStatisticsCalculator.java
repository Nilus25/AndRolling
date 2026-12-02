package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class WatchlistStatisticsCalculator {
    private WatchlistStatisticsCalculator() {
    }

    record WatchlistStatistics(int unseenCount, BigDecimal avgRating, String topGenre) {
    }

    static WatchlistStatistics calculate(List<WatchlistItemView> views) {
        return calculate(views, ScoreSourcePreference.OMDB);
    }

    static WatchlistStatistics calculate(List<WatchlistItemView> views, ScoreSourcePreference preference) {
        ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
        int unseenCount = 0;
        BigDecimal ratingSum = BigDecimal.ZERO;
        int ratedCount = 0;
        Map<String, Integer> genreCounts = new HashMap<>();

        for (WatchlistItemView view : views) {
            if (!view.seen()) {
                unseenCount++;
            }
            MediaItem item = view.item();
            Rating effectiveRating = item.rating(effectivePreference);
            if (effectiveRating != null) {
                ratingSum = ratingSum.add(effectiveRating.value());
                ratedCount++;
            }
            for (Genre genre : item.genres()) {
                genreCounts.merge(genre.label(), 1, Integer::sum);
            }
        }

        BigDecimal avgRating = ratedCount == 0
                ? null
                : ratingSum.divide(BigDecimal.valueOf(ratedCount), 1, RoundingMode.HALF_UP);

        String topGenre = genreCounts.entrySet().stream()
                .max(Map.Entry.<String, Integer>comparingByValue()
                        .thenComparing(Map.Entry.<String, Integer>comparingByKey().reversed()))
                .map(Map.Entry::getKey)
                .orElse(null);

        return new WatchlistStatistics(unseenCount, avgRating, topGenre);
    }
}
