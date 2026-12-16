package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface WatchlistDirectShareRepository {
    boolean isDirectlySharedWith(WatchlistId watchlistId, UserId recipientUserId);

    List<DirectWatchlistShare> findByWatchlist(WatchlistId watchlistId);

    List<DirectWatchlistShare> findByRecipient(UserId recipientUserId);

    List<DirectWatchlistShare> findBySharedBy(UserId ownerUserId);

    Map<WatchlistId, Integer> countByWatchlistIds(Collection<WatchlistId> watchlistIds);

    void share(DirectWatchlistShare share);

    boolean revoke(WatchlistId watchlistId, UserId recipientUserId);

    List<WatchlistId> deleteBetweenUsers(UserId firstUserId, UserId secondUserId);

    void deleteByWatchlistId(WatchlistId watchlistId);

    void deleteAllForUser(UserId userId);
}
