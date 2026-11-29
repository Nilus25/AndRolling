package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;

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
        int unseenCount = 0;
        BigDecimal ratingSum = BigDecimal.ZERO;
        int ratedCount = 0;
        Map<String, Integer> genreCounts = new HashMap<>();

        for (WatchlistItemView view : views) {
            if (!view.seen()) {
                unseenCount++;
            }
            MediaItem item = view.item();
            if (item.rating() != null) {
                ratingSum = ratingSum.add(item.rating().value());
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
