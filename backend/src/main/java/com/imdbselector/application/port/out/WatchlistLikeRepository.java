package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface WatchlistLikeRepository {
    LikeToggleResult toggleLike(UserId userId, WatchlistId watchlistId, Instant likedAt);

    boolean addLikeIdempotent(UserId userId, WatchlistId watchlistId, Instant likedAt);

    Set<WatchlistId> findLikedWatchlistIds(UserId userId, Collection<WatchlistId> watchlistIds);

    List<LikedWatchlistRecord> findLikedWatchlistsByUser(UserId userId);

    void deleteByWatchlistId(WatchlistId watchlistId);

    void deleteAllByUserAndAdjustLikeCounts(UserId userId);

    record LikeToggleResult(boolean liked, int likeCount) {
    }

    record LikedWatchlistRecord(WatchlistId watchlistId, Instant likedAt) {
    }
}
