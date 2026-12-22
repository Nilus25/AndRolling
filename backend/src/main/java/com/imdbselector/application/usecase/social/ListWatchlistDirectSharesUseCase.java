package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class ListWatchlistDirectSharesUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final UserRepository userRepository;

    public ListWatchlistDirectSharesUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistDirectShareRepository directShareRepository,
            UserRepository userRepository
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.directShareRepository = Objects.requireNonNull(directShareRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public List<DirectShareRecipient> execute(UserId actorId, WatchlistId watchlistId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
        if (!watchlist.canBeDirectlySharedBy(actorId)) {
            throw new ForbiddenException("This watchlist cannot be directly shared");
        }
        List<DirectWatchlistShare> shares = directShareRepository.findByWatchlist(watchlistId);
        if (shares.isEmpty()) {
            return List.of();
        }
        Set<UserId> recipientIds = shares.stream()
                .map(DirectWatchlistShare::recipientUserId)
                .collect(Collectors.toSet());
        Map<UserId, String> names = userRepository.findNamesByIds(recipientIds);
        return shares.stream()
                .map(share -> new DirectShareRecipient(
                        share.recipientUserId(),
                        names.getOrDefault(share.recipientUserId(), "Unknown"),
                        share.role(),
                        share.sharedAt()))
                .sorted(Comparator.comparing(DirectShareRecipient::username, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
