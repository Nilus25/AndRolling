package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class InMemoryWatchlistLikeRepository implements WatchlistLikeRepository {
    private final Map<WatchlistId, Map<UserId, Instant>> likesByWatchlist = new HashMap<>();

    @Override
    public LikeToggleResult toggleLike(UserId userId, WatchlistId watchlistId, Instant likedAt) {
        Map<UserId, Instant> users = likesByWatchlist.computeIfAbsent(watchlistId, ignored -> new HashMap<>());
        boolean liked;
        if (users.containsKey(userId)) {
            users.remove(userId);
            liked = false;
        } else {
            users.put(userId, likedAt);
            liked = true;
        }
        return new LikeToggleResult(liked, users.size());
    }

    @Override
    public boolean addLikeIdempotent(UserId userId, WatchlistId watchlistId, Instant likedAt) {
        Map<UserId, Instant> users = likesByWatchlist.computeIfAbsent(watchlistId, ignored -> new HashMap<>());
        return users.putIfAbsent(userId, likedAt) == null;
    }

    @Override
    public Set<WatchlistId> findLikedWatchlistIds(UserId userId, Collection<WatchlistId> watchlistIds) {
        if (userId == null || watchlistIds == null || watchlistIds.isEmpty()) {
            return Set.of();
        }
        Set<WatchlistId> result = new HashSet<>();
        for (WatchlistId watchlistId : watchlistIds) {
            Map<UserId, Instant> users = likesByWatchlist.get(watchlistId);
            if (users != null && users.containsKey(userId)) {
                result.add(watchlistId);
            }
        }
        return Set.copyOf(result);
    }

    @Override
    public List<LikedWatchlistRecord> findLikedWatchlistsByUser(UserId userId) {
        if (userId == null) {
            return List.of();
        }
        return likesByWatchlist.entrySet().stream()
                .filter(entry -> entry.getValue().containsKey(userId))
                .map(entry -> new LikedWatchlistRecord(entry.getKey(), entry.getValue().get(userId)))
                .sorted(Comparator.comparing(LikedWatchlistRecord::likedAt).reversed())
                .toList();
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        likesByWatchlist.remove(watchlistId);
    }

    @Override
    public void deleteAllByUserAndAdjustLikeCounts(UserId userId) {
        for (Map<UserId, Instant> users : likesByWatchlist.values()) {
            users.remove(userId);
        }
    }

    public int likeCount(WatchlistId watchlistId) {
        Map<UserId, Instant> users = likesByWatchlist.get(watchlistId);
        return users == null ? 0 : users.size();
    }
}
