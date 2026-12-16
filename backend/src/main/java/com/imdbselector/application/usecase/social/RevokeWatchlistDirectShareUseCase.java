package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Objects;

public final class RevokeWatchlistDirectShareUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistPinRepository pinRepository;
    private final TransactionPort transactionPort;

    public RevokeWatchlistDirectShareUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistPinRepository pinRepository,
            TransactionPort transactionPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.directShareRepository = Objects.requireNonNull(directShareRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void revokeByOwner(UserId ownerId, WatchlistId watchlistId, UserId recipientUserId) {
        Objects.requireNonNull(ownerId, "ownerId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(recipientUserId, "recipientUserId must not be null");
        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, ownerId, watchlistId);
            directShareRepository.revoke(watchlistId, recipientUserId);
            unpinIfNoLongerViewable(watchlist, recipientUserId);
        });
    }

    public void leaveByRecipient(UserId recipientUserId, WatchlistId watchlistId) {
        Objects.requireNonNull(recipientUserId, "recipientUserId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        transactionPort.inTransaction(() -> {
            directShareRepository.revoke(watchlistId, recipientUserId);
            watchlistRepository.findById(watchlistId)
                    .ifPresent(watchlist -> unpinIfNoLongerViewable(watchlist, recipientUserId));
        });
    }

    private void unpinIfNoLongerViewable(Watchlist watchlist, UserId recipientUserId) {
        boolean isFriend = watchlist.ownerUserId() != null
                && friendshipRepository.areFriends(recipientUserId, watchlist.ownerUserId());
        if (!watchlist.canBeViewedBy(recipientUserId, isFriend, false)) {
            pinRepository.unpin(recipientUserId, watchlist.id());
        }
    }
}
