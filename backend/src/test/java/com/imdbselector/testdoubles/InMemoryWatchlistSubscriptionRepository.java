package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class InMemoryWatchlistSubscriptionRepository implements WatchlistSubscriptionRepository {
    private final Map<UserId, Set<WatchlistId>> subscriptions = new HashMap<>();

    @Override
    public void subscribe(UserId userId, WatchlistId watchlistId) {
        subscriptions.computeIfAbsent(userId, ignored -> new HashSet<>()).add(watchlistId);
    }

    @Override
    public void unsubscribe(UserId userId, WatchlistId watchlistId) {
        Set<WatchlistId> userSubs = subscriptions.get(userId);
        if (userSubs != null) {
            userSubs.remove(watchlistId);
        }
    }

    @Override
    public boolean isSubscribed(UserId userId, WatchlistId watchlistId) {
        return subscriptions.getOrDefault(userId, Set.of()).contains(watchlistId);
    }

    @Override
    public List<WatchlistId> findSubscribedWatchlistIds(UserId userId) {
        return List.copyOf(subscriptions.getOrDefault(userId, Set.of()));
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        subscriptions.values().forEach(set -> set.remove(watchlistId));
    }

    @Override
    public void deleteByUserId(UserId userId) {
        subscriptions.remove(userId);
    }
}
