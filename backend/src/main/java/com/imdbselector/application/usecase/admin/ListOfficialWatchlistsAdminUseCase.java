package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;

public final class ListOfficialWatchlistsAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistReadRepository watchlistReadRepository;

    public ListOfficialWatchlistsAdminUseCase(
            UserRepository userRepository,
            WatchlistReadRepository watchlistReadRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
    }

    public List<WatchlistSummary> execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        List<WatchlistSummaryProjection> rows = watchlistReadRepository.findOfficialPublicSummaries();
        return rows.stream()
                .map(row -> WatchlistSummary.from(row, false, SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME))
                .toList();
    }
}
