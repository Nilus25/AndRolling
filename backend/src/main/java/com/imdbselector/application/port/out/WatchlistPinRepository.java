package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Set;

public interface WatchlistPinRepository {
    Set<WatchlistId> findPinnedWatchlistIds(UserId userId);

    int countPinnedByUser(UserId userId);

    boolean isPinned(UserId userId, WatchlistId watchlistId);

    void pin(UserId userId, WatchlistId watchlistId, Instant pinnedAt);

    void unpin(UserId userId, WatchlistId watchlistId);

    void deleteByWatchlistId(WatchlistId watchlistId);
}
