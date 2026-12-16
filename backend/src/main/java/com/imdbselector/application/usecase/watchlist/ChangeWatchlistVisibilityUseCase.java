package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

public final class ChangeWatchlistVisibilityUseCase {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SHARE_CODE_BYTES = 12;
    private static final int MAX_SHARE_CODE_ATTEMPTS = 3;

    private final WatchlistRepository watchlistRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ChangeWatchlistVisibilityUseCase(
            WatchlistRepository watchlistRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId actorId, WatchlistId watchlistId, WatchlistVisibility visibility) {
        Objects.requireNonNull(visibility, "visibility must not be null");
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            String shareCode = switch (visibility) {
                case PRIVATE, FRIENDS -> null;
                case PUBLIC -> watchlist.shareCode() != null
                        ? watchlist.shareCode()
                        : generateUniqueShareCode();
            };
            Instant now = clock.instant();
            watchlist.changeVisibility(visibility, shareCode, now);
            watchlistRepository.updateVisibility(watchlistId, visibility, shareCode, now);
            return watchlist;
        });
    }

    private String generateUniqueShareCode() {
        for (int attempt = 0; attempt < MAX_SHARE_CODE_ATTEMPTS; attempt++) {
            String candidate = randomShareCode();
            if (watchlistRepository.findByShareCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate a unique share code");
    }

    private static String randomShareCode() {
        byte[] bytes = new byte[SHARE_CODE_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
