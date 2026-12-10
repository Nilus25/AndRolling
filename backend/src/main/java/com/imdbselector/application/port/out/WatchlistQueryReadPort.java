package com.imdbselector.application.port.out;

import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.List;
import java.util.Set;

/**
 * Outbound read port for pushing watchlist filtering, sorting, statistics, and pagination into SQL.
 */
public interface WatchlistQueryReadPort {
    PagedWatchlistItems queryPage(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            SortBy sortBy,
            SortDirection sortDirection,
            ScoreSourcePreference scoreSourcePreference,
            int page,
            int size
    );

    default List<MediaId> queryMatchingMediaIds(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            ScoreSourcePreference scoreSourcePreference,
            int maxResults
    ) {
        return List.of();
    }
}
