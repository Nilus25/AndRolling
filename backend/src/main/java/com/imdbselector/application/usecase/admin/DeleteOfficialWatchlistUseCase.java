package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Objects;

public final class DeleteOfficialWatchlistUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistRoomRepository roomRepository;
    private final WatchlistLikeRepository likeRepository;
    private final TransactionPort transactionPort;

    public DeleteOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, null, transactionPort);
    }

    public DeleteOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, roomRepository, null, transactionPort);
    }

    public DeleteOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistRoomRepository roomRepository,
            WatchlistLikeRepository likeRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.roomRepository = roomRepository;
        this.likeRepository = likeRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, WatchlistId watchlistId) {
        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
            if (roomRepository != null) {
                roomRepository.deleteAllByWatchlistId(watchlist.id());
            }
            if (likeRepository != null) {
                likeRepository.deleteByWatchlistId(watchlist.id());
            }
            subscriptionRepository.deleteByWatchlistId(watchlist.id());
            watchlistRepository.detachDeletedSourceWatchlist(watchlist.id());
            watchlistRepository.deleteById(watchlist.id());
        });
    }
}
