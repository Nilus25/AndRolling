package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Objects;

public record BatchWatchlistItemsResult(
        WatchlistId watchlistId,
        List<MediaId> affectedMediaIds,
        int totalItems
) {
    public BatchWatchlistItemsResult {
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        affectedMediaIds = affectedMediaIds == null ? List.of() : List.copyOf(affectedMediaIds);
    }
}
