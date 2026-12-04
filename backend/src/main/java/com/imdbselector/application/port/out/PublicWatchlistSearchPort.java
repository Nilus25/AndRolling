package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.List;

public interface PublicWatchlistSearchPort {
    PublicWatchlistSearchPage search(LibrarySearchQuery query);

    record PublicWatchlistHit(
            WatchlistId id,
            String name,
            int itemCount,
            Instant updatedAt,
            UserId ownerUserId,
            String ownerName,
            boolean official,
            int subscriberCount,
            List<Tag> tags
    ) {
    }

    record PublicWatchlistSearchPage(
            List<PublicWatchlistHit> official,
            List<PublicWatchlistHit> community,
            boolean hasMore
    ) {
    }
}
