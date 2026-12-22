package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class ExecuteWatchlistOperationUseCase {
    public static final int MAX_ACTIVE_LISTS_PER_USER = 200;
    public static final int MAX_EXCLUDED_IDS = 10_000;

    private final WatchlistOperationSourceResolver sourceResolver;
    private final WatchlistRepository watchlistRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ExecuteWatchlistOperationUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            TransactionPort transactionPort,
            Clock clock,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                null,
                null,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                transactionPort,
                clock,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public ExecuteWatchlistOperationUseCase(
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
            TransactionPort transactionPort,
            Clock clock,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                null,
                null,
                transactionPort,
                clock,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public ExecuteWatchlistOperationUseCase(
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
            TransactionPort transactionPort,
            Clock clock,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
        this.sourceResolver = new WatchlistOperationSourceResolver(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                liveWatchlistResolver,
                listReferenceResolver,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public WatchlistOperationResult execute(UserId actorId, WatchlistOperationCommand command) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to apply watchlist operations");
        }
        Objects.requireNonNull(command, "command must not be null");
        if (command.destination() == null) {
            throw new IllegalArgumentException("Either targetWatchlistId or newWatchlistName is required");
        }
        if (command.excludedMediaIds().size() > MAX_EXCLUDED_IDS) {
            throw new IllegalArgumentException("Too many excluded media IDs (max " + MAX_EXCLUDED_IDS + ")");
        }

        return transactionPort.inTransaction(() -> {
            WatchlistOperationSourceResolver.ResolvedOperation resolved = sourceResolver.resolve(actorId, command);
            if (resolved.resultTruncated()) {
                throw new IllegalArgumentException(
                        "Operation exceeds maximum result size of "
                                + WatchlistOperationSourceResolver.MAX_RESULT_ITEMS
                                + " titles");
            }

            List<MediaId> selectedIds = new ArrayList<>(resolved.candidates().size());
            int excludedCount = 0;
            for (MediaId candidate : resolved.candidates()) {
                if (command.excludedMediaIds().contains(candidate)) {
                    excludedCount++;
                } else {
                    selectedIds.add(candidate);
                }
            }

            Instant now = clock.instant();
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");

            return switch (command.destination()) {
                case OperationDestination.ExistingWatchlist existing -> {
                    sourceResolver.authorizeExistingTarget(actorId, existing.watchlistId());
                    List<MediaId> addedIds = watchlistRepository.addItems(existing.watchlistId(), selectedIds, now);
                    int skippedDuplicates = Math.max(0, selectedIds.size() - addedIds.size());
                    Watchlist updated = WatchlistAccess.findOrThrow(watchlistRepository, existing.watchlistId());
                    boolean isOwner = updated.isOwnedBy(actorId);
                    String targetOwnerName = isOwner
                            ? ownerName
                            : userRepository.findNamesByIds(Set.of(updated.ownerUserId()))
                                    .getOrDefault(updated.ownerUserId(), "Unknown");
                    WatchlistSummary summary = WatchlistSummary.from(updated, isOwner, targetOwnerName)
                            .withCollaboration(true, isOwner ? null : WatchlistShareRole.EDITOR, !isOwner);
                    yield new WatchlistOperationResult(summary, false, addedIds, skippedDuplicates, excludedCount);
                }
                case OperationDestination.NewWatchlist newList -> {
                    List<Watchlist> existingOwned = watchlistRepository.findByOwner(actorId);
                    if (existingOwned.size() >= MAX_ACTIVE_LISTS_PER_USER) {
                        throw new DuplicateResourceException(
                                "Maximum number of watchlists (" + MAX_ACTIVE_LISTS_PER_USER + ") reached");
                    }
                    String targetName = newList.name().value();
                    if (watchlistRepository.findByOwnerAndName(actorId, targetName).isPresent()) {
                        throw new DuplicateResourceException(
                                "You already have a watchlist named '" + targetName + "'");
                    }
                    Watchlist created = Watchlist.create(actorId, targetName, selectedIds, now);
                    Watchlist saved = watchlistRepository.save(created);
                    WatchlistSummary summary = WatchlistSummary.from(saved, true, ownerName);
                    yield new WatchlistOperationResult(summary, true, saved.mediaItemIds(), 0, excludedCount);
                }
            };
        });
    }
}
