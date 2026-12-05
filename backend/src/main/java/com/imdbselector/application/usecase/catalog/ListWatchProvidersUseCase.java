package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.domain.valueobject.FeaturedWatchProviderRule;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.WatchProviderOption;

import java.util.List;
import java.util.Objects;

public final class ListWatchProvidersUseCase {
    private final MediaFilterLookupPort mediaFilterLookupPort;
    private final List<FeaturedWatchProviderRule> featuredRules;

    public ListWatchProvidersUseCase(
            MediaFilterLookupPort mediaFilterLookupPort,
            List<FeaturedWatchProviderRule> featuredRules
    ) {
        this.mediaFilterLookupPort = Objects.requireNonNull(mediaFilterLookupPort);
        this.featuredRules = featuredRules == null ? List.of() : List.copyOf(featuredRules);
    }

    public List<WatchProviderOption> execute(RegionCode optionalRegion) {
        return mediaFilterLookupPort.listWatchProviders(optionalRegion, featuredRules);
    }
}
