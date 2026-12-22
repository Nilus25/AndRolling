package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface WatchlistDirectShareRepository {
    boolean isDirectlySharedWith(WatchlistId watchlistId, UserId recipientUserId);

    Optional<WatchlistShareRole> findRole(WatchlistId watchlistId, UserId recipientUserId);

    List<DirectWatchlistShare> findByWatchlist(WatchlistId watchlistId);

    List<DirectWatchlistShare> findByRecipient(UserId recipientUserId);

    List<DirectWatchlistShare> findBySharedBy(UserId ownerUserId);

    Map<WatchlistId, Integer> countByWatchlistIds(Collection<WatchlistId> watchlistIds);

    void share(DirectWatchlistShare share);

    boolean updateRole(WatchlistId watchlistId, UserId recipientUserId, WatchlistShareRole role);

    boolean revoke(WatchlistId watchlistId, UserId recipientUserId);

    List<WatchlistId> deleteBetweenUsers(UserId firstUserId, UserId secondUserId);

    void deleteByWatchlistId(WatchlistId watchlistId);

    void deleteAllForUser(UserId userId);
}
