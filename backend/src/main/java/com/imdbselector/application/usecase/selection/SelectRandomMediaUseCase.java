package com.imdbselector.application.usecase.selection;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.usecase.watchlist.FilterSignalRequirements;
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
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final MediaFilterLookupPort mediaFilterLookupPort;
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
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                mediaItemRepository,
                userRepository,
                null,
                null,
                transactionPort,
                roulette,
                clock,
                ScoreSourcePreference.OMDB
        );
    }

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                mediaItemRepository,
                userRepository,
                null,
                null,
                transactionPort,
                roulette,
                clock,
                scoreSourcePreference
        );
    }

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                null,
                transactionPort,
                roulette,
                clock,
                scoreSourcePreference
        );
    }

    public SelectRandomMediaUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            TransactionPort transactionPort,
            CinemaRoulette roulette,
            Clock clock,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                virtualWatchlistReadPort,
                null,
                RegionCode.of("ES"),
                transactionPort,
                roulette,
                clock,
                scoreSourcePreference
        );
    }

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
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.reviewRepository = reviewRepository;
        this.virtualWatchlistReadPort = virtualWatchlistReadPort;
        this.mediaFilterLookupPort = mediaFilterLookupPort;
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
            };
        }
        return transactionPort.inTransaction(() -> {
            List<MediaId> targetMediaIds = switch (target) {
                case WatchlistTarget.Persisted persisted -> WatchlistAccess.findViewableOrThrow(
                        watchlistRepository, subscriptionRepository, actorId, persisted.id()).mediaItemIds();
                case WatchlistTarget.Virtual virtual -> {
                    if (virtualWatchlistReadPort == null) {
                        throw new IllegalStateException("VirtualWatchlistReadPort is not configured");
                    }
                    yield virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
                }
            };

            User user = userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));

            List<MediaItem> allItems = mediaItemRepository.findByIds(targetMediaIds);
            Set<MediaId> ratedIds = reviewRepository == null
                    ? Set.of()
                    : reviewRepository.findUserRatingsByUser(actorId).keySet();
            Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                    mediaFilterLookupPort, allItems, criteria, user, defaultWatchRegion);
            List<MediaItem> filtered = Watchlist.filterItems(
                    allItems,
                    criteria,
                    user.seenMediaIds(),
                    user.inProgressMediaIds(),
                    ratedIds,
                    scoreSourcePreference,
                    signalsByMediaId);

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

        List<MediaItem> allItems = mediaItemRepository.findByIds(watchlist.mediaItemIds());
        FilterCriteria guestCriteria = criteria == null ? null : criteria.forGuest();
        Map<MediaId, MediaFilterSignals> signalsByMediaId = FilterSignalRequirements.loadSignalsIfNeeded(
                mediaFilterLookupPort, allItems, guestCriteria, null, defaultWatchRegion);
        List<MediaItem> filtered = Watchlist.filterItems(
                allItems, guestCriteria, Set.of(), Set.of(), Set.of(), scoreSourcePreference, signalsByMediaId);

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
