package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.Objects;

public final class AddWatchlistItemUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final MediaItemRepository mediaItemRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public AddWatchlistItemUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, null, null, mediaItemRepository, transactionPort, clock);
    }

    public AddWatchlistItemUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository, "watchlistRepository must not be null");
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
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
            if (mediaItemRepository.findById(mediaId).isEmpty()) {
                throw new ResourceNotFoundException("Media item not found: " + mediaId.value());
            }
            return watchlistRepository.addItem(watchlistId, mediaId, clock.instant());
        });
    }
}
