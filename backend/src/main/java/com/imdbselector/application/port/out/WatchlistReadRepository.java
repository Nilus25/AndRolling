package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Collection;
import java.util.List;

public interface WatchlistReadRepository {
    List<WatchlistSummaryProjection> findSummariesByOwner(UserId ownerUserId);

    List<WatchlistSummaryProjection> findSummariesByIds(Collection<WatchlistId> ids);

    List<WatchlistSummaryProjection> findPublicSummaries();

    List<WatchlistSummaryProjection> findOfficialPublicSummaries();

    List<WatchlistSummaryProjection> findFriendsVisibleSummariesByOwners(Collection<UserId> ownerUserIds);
}
