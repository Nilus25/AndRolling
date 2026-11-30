package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ListPublicWatchlistsUseCase {
    private final WatchlistReadRepository watchlistReadRepository;
    private final UserRepository userRepository;

    public ListPublicWatchlistsUseCase(WatchlistReadRepository watchlistReadRepository, UserRepository userRepository) {
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public List<WatchlistSummary> execute(UserId userId) {
        return execute(userId, false);
    }

    public List<WatchlistSummary> execute(UserId actorId, boolean officialOnly) {
        List<WatchlistSummaryProjection> publicWatchlists = (actorId == null || officialOnly)
                ? watchlistReadRepository.findOfficialPublicSummaries()
                : watchlistReadRepository.findPublicSummaries();
        Map<UserId, String> ownerNames = WatchlistAccess.ownerNamesMapForProjections(userRepository, publicWatchlists);
        return publicWatchlists.stream()
                .map(p -> WatchlistSummary.from(
                        p,
                        p.isOwnedBy(actorId),
                        ownerNames.getOrDefault(p.ownerUserId(), "Unknown")))
                .toList();
    }
}
