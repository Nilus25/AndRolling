package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.time.Clock;
import java.util.Objects;

public final class ShareWatchlistWithFriendUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ShareWatchlistWithFriendUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.directShareRepository = Objects.requireNonNull(directShareRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void execute(UserId actorId, WatchlistId watchlistId, UserId friendUserId) {
        execute(actorId, watchlistId, friendUserId, WatchlistShareRole.VIEWER);
    }

    public void execute(UserId actorId, WatchlistId watchlistId, UserId friendUserId, WatchlistShareRole role) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(friendUserId, "friendUserId must not be null");
        WatchlistShareRole effectiveRole = role == null ? WatchlistShareRole.VIEWER : role;
        if (actorId.equals(friendUserId)) {
            throw new IllegalArgumentException("You already own this watchlist");
        }
        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            validateShareable(watchlist, actorId, effectiveRole);
            if (!friendshipRepository.areFriends(actorId, friendUserId)) {
                throw new ForbiddenException("You can only share watchlists with accepted friends");
            }
            directShareRepository.share(new DirectWatchlistShare(
                    watchlistId,
                    friendUserId,
                    actorId,
                    effectiveRole,
                    clock.instant()
            ));
        });
    }

    public void updateRole(UserId actorId, WatchlistId watchlistId, UserId friendUserId, WatchlistShareRole role) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(friendUserId, "friendUserId must not be null");
        Objects.requireNonNull(role, "role must not be null");
        if (actorId.equals(friendUserId)) {
            throw new IllegalArgumentException("You already own this watchlist");
        }
        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            validateShareable(watchlist, actorId, role);
            if (!friendshipRepository.areFriends(actorId, friendUserId)) {
                throw new ForbiddenException("You can only share watchlists with accepted friends");
            }
            boolean updated = directShareRepository.updateRole(watchlistId, friendUserId, role);
            if (!updated) {
                throw new ResourceNotFoundException("Direct share not found for recipient: " + friendUserId.value());
            }
        });
    }

    private static void validateShareable(Watchlist watchlist, UserId actorId, WatchlistShareRole role) {
        if (!watchlist.canBeDirectlySharedBy(actorId)) {
            if (watchlist.isLiveLinked() && watchlist.liveDefinition().containsVirtualSource()) {
                throw new ForbiddenException("Live-linked watchlists with personal virtual sources cannot be shared");
            }
            throw new ForbiddenException("Official or deleted watchlists cannot be directly shared");
        }
        if (watchlist.isLiveLinked() && role == WatchlistShareRole.EDITOR) {
            throw new ForbiddenException("Live-linked watchlists can only be shared with Viewer access");
        }
    }
}
