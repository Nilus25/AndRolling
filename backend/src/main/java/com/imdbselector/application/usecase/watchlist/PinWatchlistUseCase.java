package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Clock;
import java.util.Objects;

public final class PinWatchlistUseCase {
    public static final int MAX_PINS_PER_USER = 5;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistPinRepository pinRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public PinWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void pin(UserId actorId, WatchlistId watchlistId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            boolean owned = watchlist.isOwnedBy(actorId);
            boolean subscribed = subscriptionRepository.isSubscribed(actorId, watchlistId);
            boolean officialPublic = watchlist.official() && watchlist.visibility() == WatchlistVisibility.PUBLIC;
            if (!owned && !subscribed && !officialPublic) {
                throw new ForbiddenException("Only owned, subscribed, or official public watchlists can be pinned");
            }
            if (pinRepository.isPinned(actorId, watchlistId)) {
                return;
            }
            if (pinRepository.countPinnedByUser(actorId) >= MAX_PINS_PER_USER) {
                throw new DuplicateResourceException("You can pin at most " + MAX_PINS_PER_USER + " watchlists");
            }
            pinRepository.pin(new WatchlistPin(actorId, watchlistId, clock.instant()));
        });
    }

    public void unpin(UserId actorId, WatchlistId watchlistId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        transactionPort.inTransaction(() -> pinRepository.unpin(actorId, watchlistId));
    }
}
