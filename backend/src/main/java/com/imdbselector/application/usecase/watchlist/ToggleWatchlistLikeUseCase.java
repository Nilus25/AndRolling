package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Clock;
import java.util.Objects;

public final class ToggleWatchlistLikeUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistLikeRepository likeRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ToggleWatchlistLikeUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistLikeRepository likeRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.likeRepository = Objects.requireNonNull(likeRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public ToggleWatchlistLikeResult execute(UserId actorId, WatchlistId watchlistId) {
        if (actorId == null) {
            throw new ForbiddenException("Sign in to like watchlists");
        }
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = watchlistRepository.findById(watchlistId)
                    .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found: " + watchlistId.value()));
            if (watchlist.isDeleted() || watchlist.visibility() != WatchlistVisibility.PUBLIC) {
                throw new ForbiddenException("Only public watchlists can be liked");
            }
            WatchlistLikeRepository.LikeToggleResult result = likeRepository.toggleLike(
                    actorId,
                    watchlistId,
                    clock.instant()
            );
            return new ToggleWatchlistLikeResult(watchlistId, result.liked(), result.likeCount());
        });
    }

    public record ToggleWatchlistLikeResult(
            WatchlistId watchlistId,
            boolean liked,
            int likeCount
    ) {
    }
}
