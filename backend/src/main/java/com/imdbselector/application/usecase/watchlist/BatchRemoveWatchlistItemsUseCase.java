package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

public final class BatchRemoveWatchlistItemsUseCase {
    public static final int MAX_BATCH_SIZE = 10_000;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public BatchRemoveWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, null, null, transactionPort, clock);
    }

    public BatchRemoveWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public BatchWatchlistItemsResult execute(
            UserId actorId,
            WatchlistId watchlistId,
            List<MediaId> rawMediaIds
    ) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to modify a watchlist");
        }
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        if (rawMediaIds == null || rawMediaIds.isEmpty()) {
            throw new IllegalArgumentException("mediaIds must not be empty");
        }
        if (rawMediaIds.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<MediaId> distinctIds = List.copyOf(new LinkedHashSet<>(rawMediaIds));
        return transactionPort.inTransaction(() -> {
            WatchlistAccess.findEditableOrThrow(
                    watchlistRepository,
                    friendshipRepository,
                    directShareRepository,
                    actorId,
                    watchlistId
            );
            List<MediaId> removedIds = watchlistRepository.removeItems(watchlistId, distinctIds, clock.instant());
            Watchlist updated = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            return new BatchWatchlistItemsResult(watchlistId, removedIds, updated.mediaItemIds().size());
        });
    }
}
