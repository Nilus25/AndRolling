package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class PurgeDeletedWatchlistsUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final WatchlistLikeRepository likeRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;
    private final Duration retention;

    public PurgeDeletedWatchlistsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            TransactionPort transactionPort,
            Clock clock,
            Duration retention
    ) {
        this(watchlistRepository, subscriptionRepository, pinRepository, tagRepository, null, null, transactionPort, clock, retention);
    }

    public PurgeDeletedWatchlistsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            WatchlistDirectShareRepository directShareRepository,
            TransactionPort transactionPort,
            Clock clock,
            Duration retention
    ) {
        this(watchlistRepository, subscriptionRepository, pinRepository, tagRepository, directShareRepository, null, transactionPort, clock, retention);
    }

    public PurgeDeletedWatchlistsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort,
            Clock clock,
            Duration retention
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                directShareRepository,
                roomRepository,
                null,
                transactionPort,
                clock,
                retention
        );
    }

    public PurgeDeletedWatchlistsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            WatchlistLikeRepository likeRepository,
            TransactionPort transactionPort,
            Clock clock,
            Duration retention
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.directShareRepository = directShareRepository;
        this.roomRepository = roomRepository;
        this.likeRepository = likeRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
        if (retention == null || retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive");
        }
        this.retention = retention;
    }

    public int execute() {
        Instant cutoff = clock.instant().minus(retention);
        List<WatchlistId> expiredIds = watchlistRepository.findExpiredDeletedIds(cutoff);
        if (expiredIds.isEmpty()) {
            return 0;
        }
        int purged = 0;
        for (WatchlistId id : expiredIds) {
            transactionPort.inTransaction(() -> {
                pinRepository.deleteByWatchlistId(id);
                tagRepository.deleteByWatchlistId(id);
                if (roomRepository != null) {
                    roomRepository.deleteAllByWatchlistId(id);
                }
                if (directShareRepository != null) {
                    directShareRepository.deleteByWatchlistId(id);
                }
                if (likeRepository != null) {
                    likeRepository.deleteByWatchlistId(id);
                }
                subscriptionRepository.deleteByWatchlistId(id);
                watchlistRepository.detachDeletedSourceWatchlist(id);
                watchlistRepository.deleteById(id);
            });
            purged++;
        }
        return purged;
    }
}
