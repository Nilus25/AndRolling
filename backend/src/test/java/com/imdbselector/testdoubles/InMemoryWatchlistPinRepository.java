package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class InMemoryWatchlistPinRepository implements WatchlistPinRepository {
    private final Map<UserId, Set<WatchlistId>> pinsByUser = new HashMap<>();

    @Override
    public Set<WatchlistId> findPinnedWatchlistIds(UserId userId) {
        return Set.copyOf(pinsByUser.getOrDefault(userId, Set.of()));
    }

    @Override
    public int countPinnedByUser(UserId userId) {
        return pinsByUser.getOrDefault(userId, Set.of()).size();
    }

    @Override
    public boolean isPinned(UserId userId, WatchlistId watchlistId) {
        return pinsByUser.getOrDefault(userId, Set.of()).contains(watchlistId);
    }

    @Override
    public void pin(WatchlistPin pin) {
        pinsByUser.computeIfAbsent(pin.userId(), k -> new LinkedHashSet<>()).add(pin.watchlistId());
    }

    @Override
    public void unpin(UserId userId, WatchlistId watchlistId) {
        Set<WatchlistId> pins = pinsByUser.get(userId);
        if (pins != null) {
            pins.remove(watchlistId);
        }
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        for (Set<WatchlistId> pins : pinsByUser.values()) {
            pins.remove(watchlistId);
        }
    }
}
