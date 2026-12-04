package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.List;

public record WatchlistSummary(
        WatchlistId id,
        String name,
        int itemCount,
        Instant updatedAt,
        boolean owned,
        String ownerName,
        WatchlistVisibility visibility,
        String shareCode,
        boolean official,
        boolean pinned,
        List<WatchlistTag> tags
) {
    public WatchlistSummary(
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
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, false, List.of());
    }

    public static WatchlistSummary from(Watchlist watchlist, boolean owned, String ownerName) {
        return from(watchlist, owned, ownerName, false, List.of());
    }

    public static WatchlistSummary from(
            Watchlist watchlist,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<WatchlistTag> tags
    ) {
        return new WatchlistSummary(
                watchlist.id(),
                watchlist.name(),
                watchlist.mediaItemIds().size(),
                watchlist.updatedAt(),
                owned,
                ownerName,
                watchlist.visibility(),
                owned ? watchlist.shareCode() : null,
                watchlist.official(),
                pinned,
                tags == null ? List.of() : List.copyOf(tags)
        );
    }

    public static WatchlistSummary from(WatchlistSummaryProjection projection, boolean owned, String ownerName) {
        return from(projection, owned, ownerName, false, List.of());
    }

    public static WatchlistSummary from(
            WatchlistSummaryProjection projection,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<WatchlistTag> tags
    ) {
        return new WatchlistSummary(
                projection.id(),
                projection.name(),
                projection.itemCount(),
                projection.updatedAt(),
                owned,
                ownerName,
                projection.visibility(),
                owned ? projection.shareCode() : null,
                projection.official(),
                pinned,
                tags == null ? List.of() : List.copyOf(tags)
        );
    }
}
