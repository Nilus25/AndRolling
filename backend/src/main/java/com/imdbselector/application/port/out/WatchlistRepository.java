package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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

    default List<MediaId> addItems(WatchlistId watchlistId, Collection<MediaId> mediaIds, Instant updatedAt) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return List.of();
        }
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return List.of();
        }
        Watchlist watchlist = existing.get();
        List<MediaId> added = new ArrayList<>();
        for (MediaId mediaId : new LinkedHashSet<>(mediaIds)) {
            if (mediaId != null && watchlist.addItem(mediaId, updatedAt)) {
                added.add(mediaId);
            }
        }
        if (!added.isEmpty()) {
            save(watchlist);
        }
        return List.copyOf(added);
    }

    default List<MediaId> removeItems(WatchlistId watchlistId, Collection<MediaId> mediaIds, Instant updatedAt) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return List.of();
        }
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return List.of();
        }
        Watchlist watchlist = existing.get();
        List<MediaId> removed = new ArrayList<>();
        for (MediaId mediaId : new LinkedHashSet<>(mediaIds)) {
            if (mediaId != null && watchlist.removeItem(mediaId, updatedAt)) {
                removed.add(mediaId);
            }
        }
        if (!removed.isEmpty()) {
            save(watchlist);
        }
        return List.copyOf(removed);
    }

    void updateVisibility(WatchlistId id, WatchlistVisibility visibility, String shareCode, Instant updatedAt);

    default void updateRoomsEnabled(WatchlistId id, boolean roomsEnabled, Instant updatedAt) {
        Optional<Watchlist> existing = findById(id);
        if (existing.isEmpty()) {
            return;
        }
        Watchlist watchlist = existing.get();
        if (watchlist.official()) {
            watchlist.setOfficialRoomsEnabled(roomsEnabled, updatedAt);
        } else {
            watchlist.setRoomsEnabled(roomsEnabled, updatedAt);
        }
        save(watchlist);
    }

    default boolean addOfficialItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return false;
        }
        Watchlist watchlist = existing.get();
        boolean added = watchlist.addOfficialItem(mediaId, updatedAt);
        if (added) {
            save(watchlist);
        }
        return added;
    }

    default boolean removeOfficialItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        Optional<Watchlist> existing = findById(watchlistId);
        if (existing.isEmpty()) {
            return false;
        }
        Watchlist watchlist = existing.get();
        boolean removed = watchlist.removeOfficialItem(mediaId, updatedAt);
        if (removed) {
            save(watchlist);
        }
        return removed;
    }

    default void detachDeletedSourceWatchlist(WatchlistId sourceWatchlistId) {
    }

    default Map<WatchlistId, LiveWatchlistDefinition> findLiveDefinitionsByWatchlistIds(Collection<WatchlistId> ids) {
        return Map.of();
    }

    void deleteById(WatchlistId id);

    long countAll();

    long countOfficial();
}
