package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class RemoveFriendshipUseCase {
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final TransactionPort transactionPort;

    public RemoveFriendshipUseCase(
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRepository watchlistRepository,
            WatchlistPinRepository pinRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            TransactionPort transactionPort
    ) {
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.directShareRepository = Objects.requireNonNull(directShareRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, UserId otherUserId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(otherUserId, "otherUserId must not be null");
        if (actorId.equals(otherUserId)) {
            throw new IllegalArgumentException("Cannot remove friendship with yourself");
        }
        transactionPort.inTransaction(() -> {
            friendshipRepository.deleteBetween(actorId, otherUserId);
            directShareRepository.deleteBetweenUsers(actorId, otherUserId);
            cleanupNonPublicAccess(actorId, otherUserId);
            cleanupNonPublicAccess(otherUserId, actorId);
        });
    }

    private void cleanupNonPublicAccess(UserId ownerId, UserId formerFriendId) {
        Set<WatchlistId> pinnedByFormerFriend = pinRepository.findPinnedWatchlistIds(formerFriendId);
        List<Watchlist> ownedLists = watchlistRepository.findByOwner(ownerId);
        for (Watchlist watchlist : ownedLists) {
            if (watchlist.visibility() != WatchlistVisibility.PUBLIC) {
                subscriptionRepository.unsubscribe(formerFriendId, watchlist.id());
                if (pinnedByFormerFriend.contains(watchlist.id())) {
                    pinRepository.unpin(formerFriendId, watchlist.id());
                }
            }
        }
    }
}
