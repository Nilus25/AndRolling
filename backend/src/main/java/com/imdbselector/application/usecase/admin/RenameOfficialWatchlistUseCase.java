package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

public final class RenameOfficialWatchlistUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RenameOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId actorId, WatchlistId watchlistId, String newName) {
        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Watchlist name must not be blank");
        }
        String normalizedName = newName.trim();

        return transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
            Optional<Watchlist> existing = watchlistRepository.findByOwnerAndName(watchlist.ownerUserId(), normalizedName);
            if (existing.isPresent() && !existing.get().id().equals(watchlist.id())) {
                throw new DuplicateResourceException("Official watchlist already exists: " + normalizedName);
            }
            watchlist.renameOfficial(normalizedName, clock.instant());
            return watchlistRepository.save(watchlist);
        });
    }
}
