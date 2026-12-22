package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class CloneWatchlistUseCase {
    private static final int MAX_ACTIVE_LISTS_PER_USER = 200;
    private static final int MAX_COPY_ATTEMPTS = 50;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final UserRepository userRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CloneWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, subscriptionRepository, null, null, virtualWatchlistReadPort, userRepository, null, transactionPort, clock);
    }

    public CloneWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                virtualWatchlistReadPort,
                userRepository,
                null,
                transactionPort,
                clock
        );
    }

    public CloneWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.virtualWatchlistReadPort = Objects.requireNonNull(virtualWatchlistReadPort);
        this.userRepository = Objects.requireNonNull(userRepository);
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
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistSummary execute(UserId actorId, WatchlistTarget sourceTarget) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to clone a watchlist");
        }
        Objects.requireNonNull(sourceTarget, "sourceTarget must not be null");
        return transactionPort.inTransaction(() -> {
            List<Watchlist> existingOwned = watchlistRepository.findByOwner(actorId);
            if (existingOwned.size() >= MAX_ACTIVE_LISTS_PER_USER) {
                throw new DuplicateResourceException("Maximum number of watchlists (" + MAX_ACTIVE_LISTS_PER_USER + ") reached");
            }

            String baseName;
            List<MediaId> itemIds;
            switch (sourceTarget) {
                case WatchlistTarget.Persisted persisted -> {
                    Watchlist source = WatchlistAccess.findViewableOrThrow(
                            watchlistRepository, friendshipRepository, directShareRepository, actorId, persisted.id());
                    baseName = source.name();
                    itemIds = source.isLiveLinked()
                            ? liveWatchlistResolver.resolveMediaIds(source, actorId)
                            : source.mediaItemIds();
                }
                case WatchlistTarget.Virtual virtual -> {
                    baseName = virtual.kind().defaultDisplayName();
                    itemIds = virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
                }
                case WatchlistTarget.Dynamic dynamic -> {
                    baseName = "Live watchlist";
                    itemIds = liveWatchlistResolver.resolveTargetMediaIds(dynamic, actorId);
                }
                case WatchlistTarget.Empty ignored -> {
                    baseName = "Watchlist";
                    itemIds = List.of();
                }
            }

            String cloneName = allocateUniqueCopyName(actorId, baseName);
            Watchlist cloned = Watchlist.create(actorId, cloneName, itemIds, clock.instant());
            Watchlist saved = watchlistRepository.save(cloned);
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            return WatchlistSummary.from(saved, true, ownerName, false, List.of());
        });
    }

    private String allocateUniqueCopyName(UserId ownerId, String sourceName) {
        String prefix = "Copy of ";
        String firstCandidate = truncateForName(prefix + sourceName);
        if (watchlistRepository.findByOwnerAndName(ownerId, firstCandidate).isEmpty()) {
            return firstCandidate;
        }
        for (int suffix = 2; suffix <= MAX_COPY_ATTEMPTS; suffix++) {
            String suffixStr = " (" + suffix + ")";
            int maxBaseLen = WatchlistName.MAX_LENGTH - prefix.length() - suffixStr.length();
            String trimmedBase = sourceName.length() > maxBaseLen ? sourceName.substring(0, maxBaseLen) : sourceName;
            String candidate = prefix + trimmedBase + suffixStr;
            if (watchlistRepository.findByOwnerAndName(ownerId, candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new DuplicateResourceException("Too many copies of watchlist '" + sourceName + "'");
    }

    private static String truncateForName(String raw) {
        String trimmed = raw.trim();
        if (trimmed.length() <= WatchlistName.MAX_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, WatchlistName.MAX_LENGTH).trim();
    }
}
