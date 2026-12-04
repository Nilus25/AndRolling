package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class RestoreWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RestoreWatchlistUseCase(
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

    public WatchlistSummary execute(UserId actorId, WatchlistId watchlistId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = watchlistRepository.findByIdIncludingDeleted(watchlistId)
                    .filter(candidate -> candidate.isOwnedBy(actorId))
                    .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found: " + watchlistId.value()));

            if (watchlist.isDeleted()) {
                Optional<Watchlist> conflicting = watchlistRepository.findByOwnerAndName(actorId, watchlist.name());
                if (conflicting.isPresent() && !conflicting.get().id().equals(watchlist.id())) {
                    throw new DuplicateResourceException(
                            "Cannot restore watchlist because another active watchlist is named '" + watchlist.name() + "'");
                }
                watchlist.restore(clock.instant());
                watchlist = watchlistRepository.save(watchlist);
            }

            boolean pinned = pinRepository.isPinned(actorId, watchlist.id());
            List<WatchlistTag> tags = tagRepository.findTagsByWatchlistId(watchlist.id());
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            return WatchlistSummary.from(watchlist, true, ownerName, pinned, tags);
        });
    }
}
