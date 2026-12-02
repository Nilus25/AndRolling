package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class GetWatchlistItemsUseCase {
    public static final int DEFAULT_PAGE_SIZE = 40;
    public static final int MAX_PAGE_SIZE = 100;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ScoreSourcePreference scoreSourcePreference;

    public GetWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository
    ) {
        this(watchlistRepository, subscriptionRepository, mediaItemRepository, userRepository, ScoreSourcePreference.OMDB);
    }

    public GetWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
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
        Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                watchlistRepository, subscriptionRepository, actorId, watchlistId);
        List<MediaItem> items = mediaItemRepository.findByIds(watchlist.mediaItemIds());
        java.util.Optional<User> actor = actorId == null
                ? java.util.Optional.empty()
                : userRepository.findById(actorId);
        Set<MediaId> seenIds = actor.map(User::seenMediaIds).orElse(Set.of());
        Set<MediaId> inProgressIds = actor.map(User::inProgressMediaIds).orElse(Set.of());
        FilterCriteria effectiveCriteria = actorId == null && criteria != null ? criteria.forGuest() : criteria;

        List<MediaItem> filtered = Watchlist.filterItems(
                items, effectiveCriteria, seenIds, inProgressIds, scoreSourcePreference);

        List<WatchlistItemView> views = filtered.stream()
                .filter(item -> effectiveCriteria == null || !effectiveCriteria.excludeSeen() || !seenIds.contains(item.id()))
                .map(item -> new WatchlistItemView(item, seenIds.contains(item.id()), inProgressIds.contains(item.id())))
                .toList();

        SortBy effectiveSort = actorId == null && sortBy == SortBy.STARTED ? SortBy.DEFAULT : sortBy;
        return WatchlistItemSorter.sort(views, effectiveSort, sortDirection, scoreSourcePreference);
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
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }

        List<WatchlistItemView> allSorted = execute(actorId, watchlistId, criteria, sortBy, sortDirection);
        int totalItems = allSorted.size();
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        long rawFrom = (long) page * (long) size;
        int fromIndex = rawFrom >= totalItems ? totalItems : (int) rawFrom;
        int toIndex = (int) Math.min(rawFrom + size, totalItems);
        List<WatchlistItemView> slice = allSorted.subList(fromIndex, toIndex);
        boolean hasMore = toIndex < totalItems;

        WatchlistStatisticsCalculator.WatchlistStatistics stats =
                WatchlistStatisticsCalculator.calculate(allSorted, scoreSourcePreference);
        return new PagedWatchlistItems(
                slice,
                page,
                size,
                totalItems,
                totalPages,
                hasMore,
                stats.unseenCount(),
                stats.avgRating(),
                stats.topGenre()
        );
    }
}
