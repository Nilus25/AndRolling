package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.Objects;

public final class RemoveWatchlistItemUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RemoveWatchlistItemUseCase(
            WatchlistRepository watchlistRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, null, null, transactionPort, clock);
    }

    public RemoveWatchlistItemUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository, "watchlistRepository must not be null");
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public boolean execute(UserId actorId, WatchlistId watchlistId, MediaId mediaId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        return transactionPort.inTransaction(() -> {
            WatchlistAccess.findEditableOrThrow(
                    watchlistRepository,
                    friendshipRepository,
                    directShareRepository,
                    actorId,
                    watchlistId
            );
            return watchlistRepository.removeItem(watchlistId, mediaId, clock.instant());
        });
    }
}
