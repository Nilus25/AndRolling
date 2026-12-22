package com.imdbselector.application.usecase.watchlist;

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
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;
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
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final WatchlistQueryReadPort watchlistQueryReadPort;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final MediaFilterLookupPort mediaFilterLookupPort;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final AccessibleWatchlistReferenceResolver listReferenceResolver;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    WatchlistOperationSourceResolver(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            LiveWatchlistResolver liveWatchlistResolver,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.virtualWatchlistReadPort = Objects.requireNonNull(virtualWatchlistReadPort);
        this.watchlistQueryReadPort = watchlistQueryReadPort;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.reviewRepository = reviewRepository;
        this.mediaFilterLookupPort = mediaFilterLookupPort;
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

        return switch (command.spec()) {
            case WatchlistOperationSpec.FilterSlice slice -> {
                List<MediaId> matched = resolveFilteredSource(actorId, slice.source(), slice.criteria());
                boolean overflow = matched.size() > MAX_RESULT_ITEMS;
                List<MediaId> capped = overflow ? matched.subList(0, MAX_RESULT_ITEMS) : matched;
                yield new ResolvedOperation(capped.size(), 0, capped, overflow);
            }
            case WatchlistOperationSpec.Copy copy -> {
                List<MediaId> itemsA = resolveRawSource(actorId, copy.source());
                List<MediaId> candidates = WatchlistSetOperations.compute(copy.mode(), itemsA, List.of());
                yield new ResolvedOperation(itemsA.size(), 0, candidates, false);
            }
            case WatchlistOperationSpec.BinarySetOp binary -> {
                List<MediaId> itemsA = resolveRawSource(actorId, binary.sourceA());
                List<MediaId> itemsB = resolveRawSource(actorId, binary.sourceB());
                List<MediaId> candidates = WatchlistSetOperations.compute(binary.operator(), itemsA, itemsB);
                yield new ResolvedOperation(itemsA.size(), itemsB.size(), candidates, false);
            }
        };
    }

    Watchlist authorizeExistingTarget(UserId actorId, WatchlistId targetWatchlistId) {
        return WatchlistAccess.findEditableOrThrow(
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                actorId,
                targetWatchlistId
        );
    }

    private List<MediaId> resolveRawSource(UserId actorId, WatchlistTarget source) {
        return switch (source) {
            case WatchlistTarget.Persisted persisted -> {
                Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                        watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                yield watchlist.isLiveLinked()
                        ? liveWatchlistResolver.resolveMediaIds(watchlist, actorId)
                        : watchlist.mediaItemIds();
            }
            case WatchlistTarget.Virtual virtual ->
                    virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
            case WatchlistTarget.Dynamic dynamic ->
                    liveWatchlistResolver.resolveTargetMediaIds(dynamic, actorId);
            case WatchlistTarget.Empty ignored -> List.of();
        };
    }

    private WatchlistTarget resolveSqlTarget(UserId actorId, WatchlistTarget source) {
        return switch (source) {
            case WatchlistTarget.Persisted persisted -> {
                Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                        watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                yield watchlist.isLiveLinked()
                        ? liveWatchlistResolver.resolve(watchlist.liveDefinition(), actorId).effectiveTarget()
                        : persisted;
            }
            case WatchlistTarget.Virtual virtual -> virtual;
            case WatchlistTarget.Dynamic dynamic -> dynamic;
            case WatchlistTarget.Empty empty -> empty;
        };
    }

    private List<MediaId> resolveFilteredSource(
            UserId actorId,
            WatchlistTarget source,
            FilterCriteria criteria
    ) {
        FilterCriteria effectiveCriteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        boolean needUserLookup = effectiveCriteria.watchRegion() == null
                || (effectiveCriteria.subscriptions().isEmpty()
                && FilterSignalRequirements.from(effectiveCriteria).requiresFacet(SignalFacet.SUBSCRIPTION_OFFERS))
                || watchlistQueryReadPort == null;
        Optional<User> actor = needUserLookup ? userRepository.findById(actorId) : Optional.empty();
        RegionCode effectiveRegion = effectiveCriteria.watchRegion() != null
                ? effectiveCriteria.watchRegion()
                : actor.map(User::watchRegion).orElse(defaultWatchRegion);
        Set<UserSubscription> effectiveSubscriptions = !effectiveCriteria.subscriptions().isEmpty()
                ? effectiveCriteria.subscriptions()
                : actor.map(User::subscriptions).orElse(Set.of());

        if (watchlistQueryReadPort != null) {
            WatchlistTarget sqlTarget = resolveSqlTarget(actorId, source);
            Map<String, WatchlistTarget> resolvedListTargets = listReferenceResolver == null
                    ? Map.of()
                    : listReferenceResolver.resolveForSql(effectiveCriteria, actorId);
            return watchlistQueryReadPort.queryMatchingMediaIds(
                    sqlTarget,
                    actorId,
                    effectiveCriteria,
                    effectiveRegion,
                    effectiveSubscriptions,
                    scoreSourcePreference,
                    MAX_RESULT_ITEMS + 1,
                    resolvedListTargets
            );
        }

        List<MediaId> rawSourceIds = resolveRawSource(actorId, source);
        List<MediaItem> items = mediaItemRepository.findByIds(rawSourceIds);
        Set<MediaId> seenIds = actor.map(User::seenMediaIds).orElse(Set.of());
        Set<MediaId> inProgressIds = actor.map(User::inProgressMediaIds).orElse(Set.of());
        Set<MediaId> ratedIds = reviewRepository == null
                ? Set.of()
                : reviewRepository.findUserRatingsByUser(actorId).keySet();
        Map<String, Set<MediaId>> resolvedListMediaIds = listReferenceResolver == null
                ? Map.of()
                : listReferenceResolver.resolveForDomain(effectiveCriteria, actorId);
        Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                mediaFilterLookupPort, items, effectiveCriteria, actor.orElse(null), effectiveRegion);
        List<MediaItem> filtered = Watchlist.filterItems(
                items,
                effectiveCriteria,
                seenIds,
                inProgressIds,
                ratedIds,
                scoreSourcePreference,
                signalsByMediaId,
                resolvedListMediaIds
        );
        return filtered.stream()
                .map(MediaItem::id)
                .toList();
    }
}
