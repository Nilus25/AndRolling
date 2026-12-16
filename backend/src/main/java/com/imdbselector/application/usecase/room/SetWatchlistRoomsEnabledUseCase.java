package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.admin.AdminAuthorization;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

public final class SetWatchlistRoomsEnabledUseCase {
    private final WatchlistRepository watchlistRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public SetWatchlistRoomsEnabledUseCase(
            WatchlistRepository watchlistRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId actorId, WatchlistId watchlistId, boolean enabled) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            Instant now = clock.instant();
            if (watchlist.official()) {
                AdminAuthorization.requireAdmin(userRepository, actorId);
                watchlist.setOfficialRoomsEnabled(enabled, now);
            } else if (!watchlist.isOwnedBy(actorId)) {
                throw new ForbiddenException("Only the watchlist owner can change room settings");
            } else {
                watchlist.setRoomsEnabled(enabled, now);
            }
            watchlistRepository.updateRoomsEnabled(watchlistId, enabled, now);
            return watchlist;
        });
    }
}
