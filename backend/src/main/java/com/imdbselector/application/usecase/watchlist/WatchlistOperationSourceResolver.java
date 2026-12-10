package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSetOperations;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

final class WatchlistOperationSourceResolver {
    static final int MAX_RESULT_ITEMS = 10_000;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final WatchlistQueryReadPort watchlistQueryReadPort;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final MediaFilterLookupPort mediaFilterLookupPort;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    WatchlistOperationSourceResolver(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.virtualWatchlistReadPort = Objects.requireNonNull(virtualWatchlistReadPort);
        this.watchlistQueryReadPort = watchlistQueryReadPort;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.reviewRepository = reviewRepository;
        this.mediaFilterLookupPort = mediaFilterLookupPort;
        this.defaultWatchRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        this.scoreSourcePreference = scoreSourcePreference == null ? ScoreSourcePreference.OMDB : scoreSourcePreference;
    }

    record ResolvedOperation(
            int sourceACount,
            int sourceBCount,
            List<MediaId> candidates,
            boolean resultTruncated
    ) {
    }

    ResolvedOperation resolve(UserId actorId, WatchlistOperationCommand command) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required for watchlist operations");
        }
        Objects.requireNonNull(command, "command must not be null");

        if (command.mode() == WatchlistOperationMode.FILTER_SLICE) {
            List<MediaId> matched = resolveFilteredSource(actorId, command.sourceA(), command.filterCriteria());
            boolean overflow = matched.size() > MAX_RESULT_ITEMS;
            List<MediaId> capped = overflow ? matched.subList(0, MAX_RESULT_ITEMS) : matched;
            return new ResolvedOperation(capped.size(), 0, capped, overflow);
        }

        List<MediaId> itemsA = resolveRawSource(actorId, command.sourceA());
        List<MediaId> itemsB = command.mode().requiresSecondSource()
                ? resolveRawSource(actorId, command.sourceB())
                : List.of();
        List<MediaId> candidates = WatchlistSetOperations.compute(command.mode(), itemsA, itemsB);
        return new ResolvedOperation(itemsA.size(), itemsB.size(), candidates, false);
    }

    Watchlist authorizeExistingTarget(UserId actorId, WatchlistId targetWatchlistId) {
        Watchlist target = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, targetWatchlistId);
        if (target.official()) {
            throw new ForbiddenException("Official watchlists cannot be modified via user endpoints");
        }
        return target;
    }

    private List<MediaId> resolveRawSource(UserId actorId, WatchlistTarget source) {
        return switch (source) {
            case WatchlistTarget.Persisted persisted -> WatchlistAccess.findViewableOrThrow(
                    watchlistRepository, subscriptionRepository, actorId, persisted.id()).mediaItemIds();
            case WatchlistTarget.Virtual virtual ->
                    virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
        };
    }

    private List<MediaId> resolveFilteredSource(
            UserId actorId,
            WatchlistTarget source,
            FilterCriteria criteria
    ) {
        List<MediaId> rawSourceIds = resolveRawSource(actorId, source);
        FilterCriteria effectiveCriteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        boolean needUserLookup = effectiveCriteria.watchRegion() == null
                || (effectiveCriteria.subscriptions().isEmpty()
                && FilterSignalRequirements.from(effectiveCriteria).needSubscriptionOffers())
                || watchlistQueryReadPort == null;
        Optional<User> actor = needUserLookup ? userRepository.findById(actorId) : Optional.empty();
        RegionCode effectiveRegion = effectiveCriteria.watchRegion() != null
                ? effectiveCriteria.watchRegion()
                : actor.map(User::watchRegion).orElse(defaultWatchRegion);
        Set<UserSubscription> effectiveSubscriptions = !effectiveCriteria.subscriptions().isEmpty()
                ? effectiveCriteria.subscriptions()
                : actor.map(User::subscriptions).orElse(Set.of());

        if (watchlistQueryReadPort != null) {
            return watchlistQueryReadPort.queryMatchingMediaIds(
                    source,
                    actorId,
                    effectiveCriteria,
                    effectiveRegion,
                    effectiveSubscriptions,
                    scoreSourcePreference,
                    MAX_RESULT_ITEMS + 1
            );
        }

        List<MediaItem> items = mediaItemRepository.findByIds(rawSourceIds);
        Set<MediaId> seenIds = actor.map(User::seenMediaIds).orElse(Set.of());
        Set<MediaId> inProgressIds = actor.map(User::inProgressMediaIds).orElse(Set.of());
        Set<MediaId> ratedIds = reviewRepository == null
                ? Set.of()
                : reviewRepository.findUserRatingsByUser(actorId).keySet();
        Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                mediaFilterLookupPort, items, effectiveCriteria, actor.orElse(null), effectiveRegion);
        List<MediaItem> filtered = Watchlist.filterItems(
                items,
                effectiveCriteria,
                seenIds,
                inProgressIds,
                ratedIds,
                scoreSourcePreference,
                signalsByMediaId
        );
        return filtered.stream()
                .filter(item -> !effectiveCriteria.excludeSeen() || !seenIds.contains(item.id()))
                .map(MediaItem::id)
                .toList();
    }
}
