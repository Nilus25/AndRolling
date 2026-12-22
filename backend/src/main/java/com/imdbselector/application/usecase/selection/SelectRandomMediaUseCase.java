package com.imdbselector.application.usecase.selection;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.application.usecase.watchlist.FilterSignalRequirements;
import com.imdbselector.application.usecase.watchlist.LiveWatchlistResolver;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SelectionMode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class SelectRandomMediaUseCase {
    public static final int DEFAULT_REEL_SAMPLE_SIZE = 24;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final MediaFilterLookupPort mediaFilterLookupPort;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final AccessibleWatchlistReferenceResolver listReferenceResolver;
    private final RegionCode defaultWatchRegion;
    private final TransactionPort transactionPort;
    private final CinemaRoulette roulette;
    private final Clock clock;
    private final ScoreSourcePreference scoreSourcePreference;

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            RegionCode defaultWatchRegion,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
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
                null,
                null,
                defaultWatchRegion,
                transactionPort,
                roulette,
                clock,
                scoreSourcePreference
        );
    }

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            RegionCode defaultWatchRegion,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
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
                null,
                null,
                defaultWatchRegion,
                transactionPort,
                roulette,
                clock,
                scoreSourcePreference
        );
    }

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            MediaFilterLookupPort mediaFilterLookupPort,
            LiveWatchlistResolver liveWatchlistResolver,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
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
        this.liveWatchlistResolver = liveWatchlistResolver != null
                ? liveWatchlistResolver
                : new LiveWatchlistResolver(
                        watchlistRepository,
                        friendshipRepository,
                        directShareRepository,
                        virtualWatchlistReadPort,
                        userRepository,
                        null
                );
        this.listReferenceResolver = listReferenceResolver;
        this.defaultWatchRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.roulette = Objects.requireNonNull(roulette);
        this.clock = Objects.requireNonNull(clock);
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference);
    }

    public MediaItem execute(WatchlistId watchlistId, UserId actorId, FilterCriteria criteria) {
        return executeWithReel(watchlistId, actorId, criteria).picked();
    }

    public SelectionResult executeWithReel(WatchlistId watchlistId, UserId actorId, FilterCriteria criteria) {
        return executeWithReel(new WatchlistTarget.Persisted(watchlistId), actorId, criteria);
    }

    public SelectionResult executeWithReel(WatchlistTarget target, UserId actorId, FilterCriteria criteria) {
        if (actorId == null) {
            return switch (target) {
                case WatchlistTarget.Persisted persisted -> executeForGuest(persisted.id(), criteria);
                case WatchlistTarget.Virtual ignored -> throw new UnauthorizedException("Authentication required for virtual watchlists");
                case WatchlistTarget.Dynamic dynamic -> executeForGuestTarget(dynamic, criteria);
                case WatchlistTarget.Empty ignored -> executeForGuestTarget(WatchlistTarget.EMPTY, criteria);
            };
        }
        return transactionPort.inTransaction(() -> {
            List<MediaId> targetMediaIds = switch (target) {
                case WatchlistTarget.Persisted persisted -> {
                    Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                            watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                    yield watchlist.isLiveLinked()
                            ? liveWatchlistResolver.resolveMediaIds(watchlist, actorId)
                            : watchlist.mediaItemIds();
                }
                case WatchlistTarget.Virtual virtual -> {
                    if (virtualWatchlistReadPort == null) {
                        throw new IllegalStateException("VirtualWatchlistReadPort is not configured");
                    }
                    yield virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
                }
                case WatchlistTarget.Dynamic dynamic -> liveWatchlistResolver.resolveTargetMediaIds(dynamic, actorId);
                case WatchlistTarget.Empty ignored -> List.of();
            };

            User user = userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));

            List<MediaItem> allItems = mediaItemRepository.findByIds(targetMediaIds);
            Set<MediaId> ratedIds = reviewRepository == null
                    ? Set.of()
                    : reviewRepository.findUserRatingsByUser(actorId).keySet();
            Map<String, Set<MediaId>> resolvedListMediaIds = listReferenceResolver == null
                    ? Map.of()
                    : listReferenceResolver.resolveForDomain(criteria, actorId);
            Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                    mediaFilterLookupPort, allItems, criteria, user, defaultWatchRegion);
            List<MediaItem> filtered = Watchlist.filterItems(
                    allItems,
                    criteria,
                    user.seenMediaIds(),
                    user.inProgressMediaIds(),
                    ratedIds,
                    scoreSourcePreference,
                    signalsByMediaId,
                    resolvedListMediaIds);

            SelectionMode mode = (criteria != null && criteria.excludeSeen())
                    ? new SelectionMode.NotSeen(user.seenMediaIds())
                    : new SelectionMode.Random();

            MediaItem picked = roulette.spin(filtered, mode);
            List<MediaItem> reelCandidates = roulette.sampleReelCandidates(
                    filtered, mode, picked.id(), DEFAULT_REEL_SAMPLE_SIZE);
            Instant now = clock.instant();
            user.recordGenerated(picked.id(), now);
            userRepository.updateLastGenerated(actorId, picked.id(), now);
            List<MatchedStreamingOffer> offers = signalsByMediaId
                    .getOrDefault(picked.id(), MediaFilterSignals.EMPTY)
                    .regionOffers();
            return new SelectionResult(picked, reelCandidates, offers);
        });
    }

    private SelectionResult executeForGuest(WatchlistId watchlistId, FilterCriteria criteria) {
        Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                watchlistRepository, subscriptionRepository, null, watchlistId);
        List<MediaId> mediaIds = watchlist.isLiveLinked()
                ? liveWatchlistResolver.resolveMediaIds(watchlist, null)
                : watchlist.mediaItemIds();
        return executeForGuestMediaIds(mediaIds, criteria);
    }

    private SelectionResult executeForGuestTarget(WatchlistTarget target, FilterCriteria criteria) {
        List<MediaId> mediaIds = liveWatchlistResolver.resolveTargetMediaIds(target, null);
        return executeForGuestMediaIds(mediaIds, criteria);
    }

    private SelectionResult executeForGuestMediaIds(List<MediaId> mediaIds, FilterCriteria criteria) {
        List<MediaItem> allItems = mediaItemRepository.findByIds(mediaIds);
        FilterCriteria guestCriteria = criteria == null ? null : criteria.forGuest();
        Map<String, Set<MediaId>> resolvedListMediaIds = listReferenceResolver == null
                ? Map.of()
                : listReferenceResolver.resolveForDomain(guestCriteria, null);
        Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                mediaFilterLookupPort, allItems, guestCriteria, null, defaultWatchRegion);
        List<MediaItem> filtered = Watchlist.filterItems(
                allItems, guestCriteria, Set.of(), Set.of(), Set.of(), scoreSourcePreference, signalsByMediaId, resolvedListMediaIds);

        SelectionMode mode = new SelectionMode.Random();
        MediaItem picked = roulette.spin(filtered, mode);
        List<MediaItem> reelCandidates = roulette.sampleReelCandidates(
                filtered, mode, picked.id(), DEFAULT_REEL_SAMPLE_SIZE);
        List<MatchedStreamingOffer> offers = signalsByMediaId
                .getOrDefault(picked.id(), MediaFilterSignals.EMPTY)
                .regionOffers();
        return new SelectionResult(picked, reelCandidates, offers);
    }
}
