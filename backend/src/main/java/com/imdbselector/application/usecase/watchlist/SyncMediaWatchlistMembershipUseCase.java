package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class SyncMediaWatchlistMembershipUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public SyncMediaWatchlistMembershipUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository, "watchlistRepository must not be null");
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public List<WatchlistId> execute(UserId actorId, MediaId mediaId, Set<WatchlistId> desiredWatchlistIds) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Set<WatchlistId> desired = desiredWatchlistIds == null ? Set.of() : new LinkedHashSet<>(desiredWatchlistIds);

        return transactionPort.inTransaction(() -> {
            if (mediaItemRepository.findById(mediaId).isEmpty()) {
                throw new ResourceNotFoundException("Media item not found: " + mediaId.value());
            }

            List<Watchlist> ownedWatchlists = watchlistRepository.findByOwner(actorId).stream()
                    .filter(w -> !w.official() && !w.isDeleted())
                    .toList();

            Set<WatchlistId> ownedIds = new LinkedHashSet<>();
            for (Watchlist w : ownedWatchlists) {
                ownedIds.add(w.id());
            }

            for (WatchlistId targetId : desired) {
                if (!ownedIds.contains(targetId)) {
                    throw new ForbiddenException("Only your own non-official watchlists can be modified");
                }
            }

            Instant now = clock.instant();
            List<WatchlistId> result = new ArrayList<>();
            for (Watchlist watchlist : ownedWatchlists) {
                boolean shouldContain = desired.contains(watchlist.id());
                boolean currentlyContains = watchlist.mediaItemIds().contains(mediaId);
                if (shouldContain && !currentlyContains) {
                    watchlistRepository.addItem(watchlist.id(), mediaId, now);
                } else if (!shouldContain && currentlyContains) {
                    watchlistRepository.removeItem(watchlist.id(), mediaId, now);
                }
                if (shouldContain) {
                    result.add(watchlist.id());
                }
            }
            return List.copyOf(result);
        });
    }
}
