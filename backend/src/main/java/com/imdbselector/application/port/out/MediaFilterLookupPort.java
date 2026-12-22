package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.FeaturedWatchProviderRule;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchProviderOption;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface MediaFilterLookupPort {
    Map<MediaId, MediaFilterSignals> loadSignals(
            Set<MediaId> mediaIds,
            UserId actorId,
            RegionCode region,
            Set<SignalFacet> facets,
            Set<UserSubscription> subscriptions
    );

    List<WatchProviderOption> listWatchProviders(
            RegionCode optionalRegion,
            List<FeaturedWatchProviderRule> featuredRules
    );

    Set<String> listAvailableOriginCountries();

    Set<String> listAvailableOriginalLanguages();

    Set<String> listAvailableCertifications();

    Set<String> listAvailableSeriesStatuses();

    default List<String> listPopularCommunityTagLabels(int limit) {
        return List.of();
    }
}
