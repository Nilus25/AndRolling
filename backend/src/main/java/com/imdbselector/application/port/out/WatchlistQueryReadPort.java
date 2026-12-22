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
import java.util.Map;
import java.util.Set;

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
            int size,
            Map<String, WatchlistTarget> resolvedListTargets
    );

    default PagedWatchlistItems queryPage(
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
    ) {
        return queryPage(
                target,
                actorId,
                criteria,
                effectiveWatchRegion,
                effectiveSubscriptions,
                sortBy,
                sortDirection,
                scoreSourcePreference,
                page,
                size,
                Map.of()
        );
    }

    default List<MediaId> queryMatchingMediaIds(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            ScoreSourcePreference scoreSourcePreference,
            int maxResults,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        return List.of();
    }

    default List<MediaId> queryMatchingMediaIds(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            ScoreSourcePreference scoreSourcePreference,
            int maxResults
    ) {
        return queryMatchingMediaIds(
                target,
                actorId,
                criteria,
                effectiveWatchRegion,
                effectiveSubscriptions,
                scoreSourcePreference,
                maxResults,
                Map.of()
        );
    }

    default int countTargetItems(WatchlistTarget target, UserId actorId) {
        return 0;
    }
}
