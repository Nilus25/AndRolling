package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistTag;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class RenameWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RenameWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistSummary execute(UserId actorId, WatchlistId watchlistId, String rawName) {
        WatchlistName validName = WatchlistName.of(rawName);
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            if (watchlist.official()) {
                throw new ForbiddenException("Official watchlists cannot be renamed");
            }
            Optional<Watchlist> existing = watchlistRepository.findByOwnerAndName(actorId, validName.value());
            if (existing.isPresent() && !existing.get().id().equals(watchlist.id())) {
                throw new DuplicateResourceException("You already have a watchlist named '" + validName.value() + "'");
            }
            watchlist.rename(validName.value(), clock.instant());
            Watchlist saved = watchlistRepository.save(watchlist);
            boolean pinned = pinRepository.isPinned(actorId, saved.id());
            List<WatchlistTag> tags = tagRepository.findTagsByWatchlistId(saved.id());
            String ownerName = userRepository.findNamesByIds(java.util.Set.of(actorId)).getOrDefault(actorId, "You");
            return WatchlistSummary.from(saved, true, ownerName, pinned, tags);
        });
    }
}
