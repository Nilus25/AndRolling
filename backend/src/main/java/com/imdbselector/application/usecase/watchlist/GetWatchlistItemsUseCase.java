package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class GetWatchlistItemsUseCase {
    public static final int DEFAULT_PAGE_SIZE = 40;
    public static final int MAX_PAGE_SIZE = 100;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final MediaFilterLookupPort mediaFilterLookupPort;
    private final WatchlistQueryReadPort watchlistQueryReadPort;
    private final CatalogSearchReadPort catalogSearchReadPort;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final AccessibleWatchlistReferenceResolver listReferenceResolver;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    public GetWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            CatalogSearchReadPort catalogSearchReadPort,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                null,
                null,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                virtualWatchlistReadPort,
                mediaFilterLookupPort,
                watchlistQueryReadPort,
                catalogSearchReadPort,
                null,
                null,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public GetWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            CatalogSearchReadPort catalogSearchReadPort,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                virtualWatchlistReadPort,
                mediaFilterLookupPort,
                watchlistQueryReadPort,
                catalogSearchReadPort,
                null,
                null,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public GetWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            CatalogSearchReadPort catalogSearchReadPort,
            LiveWatchlistResolver liveWatchlistResolver,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.reviewRepository = reviewRepository;
        this.virtualWatchlistReadPort = virtualWatchlistReadPort;
        this.mediaFilterLookupPort = mediaFilterLookupPort;
        this.watchlistQueryReadPort = watchlistQueryReadPort;
        this.catalogSearchReadPort = catalogSearchReadPort;
        this.liveWatchlistResolver = liveWatchlistResolver != null
                ? liveWatchlistResolver
                : new LiveWatchlistResolver(
                        watchlistRepository,
                        friendshipRepository,
                        directShareRepository,
                        virtualWatchlistReadPort,
                        userRepository,
                        watchlistQueryReadPort
                );
        this.listReferenceResolver = listReferenceResolver;
        this.defaultWatchRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference);
    }

    public List<WatchlistItemView> execute(UserId actorId, WatchlistId watchlistId, FilterCriteria criteria) {
        return execute(actorId, watchlistId, criteria, SortBy.DEFAULT, SortDirection.DESC);
    }

    public List<WatchlistItemView> execute(
            UserId actorId,
            WatchlistId watchlistId,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        return execute(actorId, new WatchlistTarget.Persisted(watchlistId), criteria, sortBy, sortDirection);
    }

    public List<WatchlistItemView> execute(
            UserId actorId,
            WatchlistTarget target,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        List<MediaId> targetMediaIds;
        Map<MediaId, java.time.Instant> addedAtByMediaId = Map.of();
        switch (target) {
            case WatchlistTarget.Persisted persisted -> {
                Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                        watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                if (watchlist.isLiveLinked()) {
                    targetMediaIds = liveWatchlistResolver.resolveMediaIds(watchlist, actorId);
                } else {
                    targetMediaIds = watchlist.mediaItemIds();
                    addedAtByMediaId = watchlistRepository.findAddedAtByWatchlist(persisted.id());
                }
            }
            case WatchlistTarget.Virtual virtual -> {
                if (actorId == null) {
                    throw new UnauthorizedException("Authentication required for virtual watchlists");
                }
                if (virtualWatchlistReadPort == null) {
                    throw new IllegalStateException("VirtualWatchlistReadPort is not configured");
                }
                targetMediaIds = virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
                addedAtByMediaId = synthesizeVirtualRecencyOrder(targetMediaIds);
            }
            case WatchlistTarget.Dynamic dynamic -> targetMediaIds = liveWatchlistResolver.resolveTargetMediaIds(dynamic, actorId);
            case WatchlistTarget.Empty ignored -> targetMediaIds = List.of();
        }
        List<MediaItem> items = mediaItemRepository.findByIds(targetMediaIds);
        java.util.Optional<User> actor = actorId == null
                ? java.util.Optional.empty()
                : userRepository.findById(actorId);
        Set<MediaId> seenIds = actor.map(User::seenMediaIds).orElse(Set.of());
        Set<MediaId> inProgressIds = actor.map(User::inProgressMediaIds).orElse(Set.of());
        Map<MediaId, Rating> userRatings = (actorId != null && reviewRepository != null)
                ? reviewRepository.findUserRatingsByUser(actorId)
                : Map.of();
        Map<MediaId, LocalDate> lastWatchedDates = (actorId != null && reviewRepository != null)
                ? reviewRepository.findLastWatchedDatesByUser(actorId)
                : Map.of();
        FilterCriteria effectiveCriteria = actorId == null && criteria != null ? criteria.forGuest() : criteria;
        Map<String, Set<MediaId>> resolvedListMediaIds = listReferenceResolver == null
                ? Map.of()
                : listReferenceResolver.resolveForDomain(effectiveCriteria, actorId);
        Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                mediaFilterLookupPort, items, effectiveCriteria, actor.orElse(null), defaultWatchRegion);

        List<MediaItem> filtered = Watchlist.filterItems(
                items,
                effectiveCriteria,
                seenIds,
                inProgressIds,
                userRatings.keySet(),
                scoreSourcePreference,
                signalsByMediaId,
                resolvedListMediaIds);

        final Map<MediaId, Instant> addedAtLookup = addedAtByMediaId;
        List<WatchlistItemView> views = filtered.stream()
                .map(item -> {
                    Rating userRating = userRatings.get(item.id());
                    List<MatchedStreamingOffer> offers = signalsByMediaId
                            .getOrDefault(item.id(), MediaFilterSignals.EMPTY)
                            .regionOffers();
                    return new WatchlistItemView(
                            item,
                            seenIds.contains(item.id()),
                            inProgressIds.contains(item.id()),
                            userRating == null ? null : userRating.value(),
                            lastWatchedDates.get(item.id()),
                            offers,
                            addedAtLookup.get(item.id())
                    );
                })
                .toList();

        SortBy effectiveSort = actorId == null && (sortBy == SortBy.STARTED || sortBy == SortBy.MY_RATING || sortBy == SortBy.WATCHED_AT)
                ? SortBy.DEFAULT
                : sortBy;
        return WatchlistItemSorter.sort(views, effectiveSort, sortDirection, scoreSourcePreference);
    }

    private static Map<MediaId, Instant> synthesizeVirtualRecencyOrder(List<MediaId> orderedIds) {
        if (orderedIds == null || orderedIds.isEmpty()) {
            return Map.of();
        }
        Map<MediaId, Instant> result = new LinkedHashMap<>(orderedIds.size());
        int total = orderedIds.size();
        for (int i = 0; i < total; i++) {
            result.putIfAbsent(orderedIds.get(i), Instant.ofEpochMilli(total - i));
        }
        return result;
    }

    public PagedWatchlistItems executePaged(
            UserId actorId,
            WatchlistId watchlistId,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection,
            int page,
            int size
    ) {
        return executePaged(actorId, new WatchlistTarget.Persisted(watchlistId), criteria, sortBy, sortDirection, page, size);
    }

    public PagedWatchlistItems executePaged(
            UserId actorId,
            WatchlistTarget target,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }

        if (watchlistQueryReadPort != null) {
            return enrichOwnedWatchlistIds(
                    actorId,
                    executePagedViaSql(actorId, target, criteria, sortBy, sortDirection, page, size)
            );
        }

        int unavailableSourceCount = 0;
        if (target instanceof WatchlistTarget.Persisted persisted) {
            Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                    watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
            if (watchlist.isLiveLinked()) {
                unavailableSourceCount = liveWatchlistResolver
                        .resolve(watchlist.liveDefinition(), actorId)
                        .unavailableSourceCount();
            }
        }

        List<WatchlistItemView> allSorted = execute(actorId, target, criteria, sortBy, sortDirection);
        int totalItems = allSorted.size();
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        long rawFrom = (long) page * (long) size;
        int fromIndex = rawFrom >= totalItems ? totalItems : (int) rawFrom;
        int toIndex = (int) Math.min(rawFrom + size, totalItems);
        List<WatchlistItemView> slice = allSorted.subList(fromIndex, toIndex);
        boolean hasMore = toIndex < totalItems;

        WatchlistStatisticsCalculator.WatchlistStatistics stats =
                WatchlistStatisticsCalculator.calculate(allSorted, scoreSourcePreference);
        return enrichOwnedWatchlistIds(
                actorId,
                new PagedWatchlistItems(
                        slice,
                        page,
                        size,
                        totalItems,
                        totalPages,
                        hasMore,
                        stats.unseenCount(),
                        stats.avgRating(),
                        stats.topGenre(),
                        unavailableSourceCount
                )
        );
    }

    private PagedWatchlistItems enrichOwnedWatchlistIds(UserId actorId, PagedWatchlistItems result) {
        if (actorId == null || catalogSearchReadPort == null || result.items().isEmpty()) {
            return result;
        }
        List<MediaId> pageMediaIds = result.items().stream()
                .map(view -> view.item().id())
                .distinct()
                .toList();
        Map<MediaId, List<WatchlistId>> ownedByMedia = catalogSearchReadPort.findOwnedWatchlistsContaining(actorId, pageMediaIds);
        List<WatchlistItemView> enriched = result.items().stream()
                .map(view -> view.withInOwnedWatchlistIds(ownedByMedia.getOrDefault(view.item().id(), List.of())))
                .toList();
        return new PagedWatchlistItems(
                enriched,
                result.page(),
                result.size(),
                result.totalItems(),
                result.totalPages(),
                result.hasMore(),
                result.unseenCount(),
                result.avgRating(),
                result.topGenre(),
                result.unavailableSourceCount()
        );
    }

    private PagedWatchlistItems executePagedViaSql(
            UserId actorId,
            WatchlistTarget target,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection,
            int page,
            int size
    ) {
        WatchlistTarget effectiveTarget = target;
        int unavailableSourceCount = 0;
        switch (target) {
            case WatchlistTarget.Persisted persisted -> {
                Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                        watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                if (watchlist.isLiveLinked()) {
                    LiveWatchlistResolver.ResolvedLiveWatchlist resolved =
                            liveWatchlistResolver.resolve(watchlist.liveDefinition(), actorId);
                    effectiveTarget = resolved.effectiveTarget();
                    unavailableSourceCount = resolved.unavailableSourceCount();
                }
            }
            case WatchlistTarget.Virtual ignored -> {
                if (actorId == null) {
                    throw new UnauthorizedException("Authentication required for virtual watchlists");
                }
            }
            case WatchlistTarget.Dynamic ignored -> {
            }
            case WatchlistTarget.Empty ignored -> {
            }
        }
        FilterCriteria effectiveCriteria = actorId == null && criteria != null
                ? criteria.forGuest()
                : (criteria == null ? FilterCriteria.unfiltered() : criteria);
        Map<String, WatchlistTarget> resolvedListTargets = listReferenceResolver == null
                ? Map.of()
                : listReferenceResolver.resolveForSql(effectiveCriteria, actorId);
        boolean needUserLookup = actorId != null
                && (effectiveCriteria.watchRegion() == null
                || (effectiveCriteria.subscriptions().isEmpty()
                && FilterSignalRequirements.from(effectiveCriteria).requiresFacet(SignalFacet.SUBSCRIPTION_OFFERS)));
        java.util.Optional<User> actor = needUserLookup
                ? userRepository.findById(actorId)
                : java.util.Optional.empty();
        RegionCode effectiveRegion = effectiveCriteria.watchRegion() != null
                ? effectiveCriteria.watchRegion()
                : actor.map(User::watchRegion).orElse(defaultWatchRegion);
        Set<UserSubscription> effectiveSubscriptions = !effectiveCriteria.subscriptions().isEmpty()
                ? effectiveCriteria.subscriptions()
                : actor.map(User::subscriptions).orElse(Set.of());
        SortBy effectiveSort = actorId == null
                && (sortBy == SortBy.STARTED || sortBy == SortBy.MY_RATING || sortBy == SortBy.WATCHED_AT)
                ? SortBy.DEFAULT
                : (sortBy == null ? SortBy.DEFAULT : sortBy);
        return watchlistQueryReadPort.queryPage(
                effectiveTarget,
                actorId,
                effectiveCriteria,
                effectiveRegion,
                effectiveSubscriptions,
                effectiveSort,
                sortDirection,
                scoreSourcePreference,
                page,
                size,
                resolvedListTargets
        ).withUnavailableSourceCount(unavailableSourceCount);
    }
}
