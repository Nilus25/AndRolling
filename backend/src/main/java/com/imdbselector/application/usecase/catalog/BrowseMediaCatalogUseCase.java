package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.CatalogSearchReadPort.CatalogFilterContext;
import com.imdbselector.application.port.out.CatalogSearchReadPort.LocalBrowsePage;
import com.imdbselector.application.port.out.CatalogSearchReadPort.LocalSearchHit;
import com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase.CatalogSearchItem;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class BrowseMediaCatalogUseCase {
    public static final int DEFAULT_LIMIT = 24;
    public static final int MAX_LIMIT = 24;
    public static final int MAX_OFFSET = 5000;

    private final CatalogSearchReadPort catalogSearchReadPort;
    private final UserRepository userRepository;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    public BrowseMediaCatalogUseCase(CatalogSearchReadPort catalogSearchReadPort) {
        this(catalogSearchReadPort, null, RegionCode.of("ES"), ScoreSourcePreference.OMDB);
    }

    public BrowseMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            UserRepository userRepository,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.catalogSearchReadPort = Objects.requireNonNull(catalogSearchReadPort, "catalogSearchReadPort must not be null");
        this.userRepository = userRepository;
        this.defaultWatchRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        this.scoreSourcePreference = scoreSourcePreference == null ? ScoreSourcePreference.OMDB : scoreSourcePreference;
    }

    public BrowseResponse execute(
            UserId actorId,
            MediaTypeFilter typeFilter,
            Integer requestedOffset,
            Integer requestedLimit
    ) {
        return execute(actorId, typeFilter, null, requestedOffset, requestedLimit);
    }

    public BrowseResponse execute(
            UserId actorId,
            MediaTypeFilter typeFilter,
            FilterCriteria filterCriteria,
            Integer requestedOffset,
            Integer requestedLimit
    ) {
        MediaTypeFilter effectiveType = typeFilter == null ? MediaTypeFilter.ALL : typeFilter;
        int offset = validateOffset(requestedOffset);
        int limit = clampLimit(requestedLimit);

        CatalogFilterContext filterContext = CatalogFilterResolver.resolve(
                filterCriteria, actorId, userRepository, defaultWatchRegion, scoreSourcePreference);
        LocalBrowsePage page = catalogSearchReadPort.browseLocalCatalog(
                effectiveType, filterContext, offset, limit);
        List<CatalogSearchItem> items = new ArrayList<>(page.hits().size());
        for (LocalSearchHit hit : page.hits()) {
            items.add(SearchMediaCatalogUseCase.fromLocal(hit));
        }

        if (actorId != null && !items.isEmpty()) {
            List<MediaId> localIds = items.stream()
                    .map(CatalogSearchItem::mediaId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!localIds.isEmpty()) {
                Map<MediaId, List<WatchlistId>> membership =
                        catalogSearchReadPort.findOwnedWatchlistsContaining(actorId, localIds);
                List<CatalogSearchItem> enriched = new ArrayList<>(items.size());
                for (CatalogSearchItem item : items) {
                    List<WatchlistId> listIds = item.mediaId() == null
                            ? List.of()
                            : membership.getOrDefault(item.mediaId(), List.of());
                    enriched.add(item.withWatchlists(listIds));
                }
                items = enriched;
            }
        }

        Integer nextOffset = page.hasMore() ? offset + limit : null;
        return new BrowseResponse(effectiveType, offset, limit, page.hasMore(), nextOffset, List.copyOf(items));
    }

    private static int validateOffset(Integer requestedOffset) {
        if (requestedOffset == null) {
            return 0;
        }
        if (requestedOffset < 0 || requestedOffset > MAX_OFFSET) {
            throw new IllegalArgumentException("Offset must be between 0 and " + MAX_OFFSET);
        }
        return requestedOffset;
    }

    private static int clampLimit(Integer requestedLimit) {
        if (requestedLimit == null) {
            return DEFAULT_LIMIT;
        }
        if (requestedLimit < 1) {
            return 1;
        }
        return Math.min(requestedLimit, MAX_LIMIT);
    }

    public record BrowseResponse(
            MediaTypeFilter typeFilter,
            int offset,
            int limit,
            boolean hasMore,
            Integer nextOffset,
            List<CatalogSearchItem> items
    ) {
    }
}
