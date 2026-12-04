package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.Objects;

public final class DeleteWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public DeleteWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            TransactionPort transactionPort
    ) {
        this(watchlistRepository, subscriptionRepository, transactionPort, Clock.systemUTC());
    }

    public DeleteWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void execute(UserId actorId, WatchlistId watchlistId) {
        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            if (watchlist.official()) {
                throw new ForbiddenException("Official watchlists cannot be deleted via user endpoints");
            }
            watchlist.softDelete(clock.instant());
            watchlistRepository.save(watchlist);
        });
    }
}
