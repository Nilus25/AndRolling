package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WatchlistItemView(
        MediaItem item,
        boolean seen,
        boolean inProgress,
        BigDecimal userRating,
        LocalDate lastWatchedAt
) {
    public WatchlistItemView(MediaItem item, boolean seen) {
        this(item, seen, false, null, null);
    }

    public WatchlistItemView(MediaItem item, boolean seen, boolean inProgress) {
        this(item, seen, inProgress, null, null);
    }
}
