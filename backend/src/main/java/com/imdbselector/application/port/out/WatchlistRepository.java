package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface WatchlistRepository {
    List<Watchlist> findByOwner(UserId ownerUserId);

    List<Watchlist> findByIds(Collection<WatchlistId> ids);

    List<Watchlist> findPublicWatchlists();

    Optional<Watchlist> findById(WatchlistId id);

    Optional<Watchlist> findByIdIncludingDeleted(WatchlistId id);

    List<WatchlistId> findExpiredDeletedIds(Instant cutoff);

    Optional<Watchlist> findByOwnerAndName(UserId ownerUserId, String name);

    Optional<Watchlist> findByShareCode(String shareCode);

    Watchlist save(Watchlist watchlist);

    default Map<MediaId, Instant> findAddedAtByWatchlist(WatchlistId id) {
        return Map.of();
    }

    default boolean addItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return false;
        }
        Watchlist watchlist = existing.get();
        boolean added = watchlist.addItem(mediaId, updatedAt);
        if (added) {
            save(watchlist);
        }
        return added;
    }

    default boolean removeItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return false;
        }
        Watchlist watchlist = existing.get();
        boolean removed = watchlist.removeItem(mediaId, updatedAt);
        if (removed) {
            save(watchlist);
        }
        return removed;
    }

    void updateVisibility(WatchlistId id, WatchlistVisibility visibility, String shareCode, Instant updatedAt);

    void deleteById(WatchlistId id);

    long countAll();

    long countOfficial();
}
