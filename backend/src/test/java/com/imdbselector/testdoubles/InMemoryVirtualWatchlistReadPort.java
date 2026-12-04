package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class InMemoryVirtualWatchlistReadPort implements VirtualWatchlistReadPort {
    private final Map<UserId, Map<VirtualWatchlistKind, List<MediaId>>> store = new HashMap<>();

    public void put(UserId userId, VirtualWatchlistKind kind, List<MediaId> ids) {
        store.computeIfAbsent(userId, k -> new EnumMap<>(VirtualWatchlistKind.class)).put(kind, List.copyOf(ids));
    }

    @Override
    public List<MediaId> findMediaIds(UserId userId, VirtualWatchlistKind kind) {
        return store.getOrDefault(userId, Map.of()).getOrDefault(kind, List.of());
    }

    @Override
    public Map<VirtualWatchlistKind, Integer> countByKind(UserId userId) {
        Map<VirtualWatchlistKind, Integer> counts = new EnumMap<>(VirtualWatchlistKind.class);
        for (VirtualWatchlistKind kind : VirtualWatchlistKind.values()) {
            counts.put(kind, findMediaIds(userId, kind).size());
        }
        return counts;
    }
}
