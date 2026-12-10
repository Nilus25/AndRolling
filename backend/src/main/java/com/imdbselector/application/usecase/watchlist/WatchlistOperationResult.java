package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.valueobject.MediaId;

import java.util.List;
import java.util.Objects;

public record WatchlistOperationResult(
        WatchlistSummary watchlist,
        boolean createdNewWatchlist,
        List<MediaId> addedMediaIds,
        int skippedDuplicateCount,
        int excludedCount
) {
    public WatchlistOperationResult {
        Objects.requireNonNull(watchlist, "watchlist must not be null");
        addedMediaIds = addedMediaIds == null ? List.of() : List.copyOf(addedMediaIds);
    }
}
