package com.imdbselector.application.usecase.watchlist;

import java.math.BigDecimal;
import java.util.List;

public record PagedWatchlistItems(
        List<WatchlistItemView> items,
        int page,
        int size,
        int totalItems,
        int totalPages,
        boolean hasMore,
        int unseenCount,
        BigDecimal avgRating,
        String topGenre,
        int unavailableSourceCount
) {
    public PagedWatchlistItems(
            List<WatchlistItemView> items,
            int page,
            int size,
            int totalItems,
            int totalPages,
            boolean hasMore,
            int unseenCount,
            BigDecimal avgRating,
            String topGenre
    ) {
        this(items, page, size, totalItems, totalPages, hasMore, unseenCount, avgRating, topGenre, 0);
    }

    public PagedWatchlistItems withUnavailableSourceCount(int count) {
        return new PagedWatchlistItems(
                items,
                page,
                size,
                totalItems,
                totalPages,
                hasMore,
                unseenCount,
                avgRating,
                topGenre,
                Math.max(0, count)
        );
    }
}
