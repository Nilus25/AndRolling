package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistName;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

public final class CreateEmptyWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateEmptyWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository, "watchlistRepository must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public WatchlistSummary execute(UserId actorId, String rawName) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        WatchlistName validatedName = WatchlistName.of(rawName);
        Watchlist saved = transactionPort.inTransaction(() -> {
            if (watchlistRepository.findByOwnerAndName(actorId, validatedName.value()).isPresent()) {
                throw new DuplicateResourceException("You already have a watchlist named '" + validatedName.value() + "'");
            }
            Watchlist created = Watchlist.create(actorId, validatedName.value(), List.of(), clock.instant());
            return watchlistRepository.save(created);
        });
        return WatchlistSummary.from(saved, true, "You");
    }
}
