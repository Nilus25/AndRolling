package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;

public record WatchlistSummary(
        WatchlistId id,
        String name,
        int itemCount,
        Instant updatedAt,
        boolean owned,
        String ownerName,
        WatchlistVisibility visibility,
        String shareCode,
        boolean official
) {
    public static WatchlistSummary from(Watchlist watchlist, boolean owned, String ownerName) {
        return new WatchlistSummary(
                watchlist.id(),
                watchlist.name(),
                watchlist.mediaItemIds().size(),
                watchlist.updatedAt(),
                owned,
                ownerName,
                watchlist.visibility(),
                owned ? watchlist.shareCode() : null,
                watchlist.official()
        );
    }

    public static WatchlistSummary from(WatchlistSummaryProjection projection, boolean owned, String ownerName) {
        return new WatchlistSummary(
                projection.id(),
                projection.name(),
                projection.itemCount(),
                projection.updatedAt(),
                owned,
                ownerName,
                projection.visibility(),
                owned ? projection.shareCode() : null,
                projection.official()
        );
    }
}
