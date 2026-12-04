package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ListOfficialWatchlistsAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistReadRepository watchlistReadRepository;
    private final WatchlistTagRepository watchlistTagRepository;

    public ListOfficialWatchlistsAdminUseCase(
            UserRepository userRepository,
            WatchlistReadRepository watchlistReadRepository,
            WatchlistTagRepository watchlistTagRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.watchlistTagRepository = Objects.requireNonNull(watchlistTagRepository);
    }

    public List<WatchlistSummary> execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        List<WatchlistSummaryProjection> rows = watchlistReadRepository.findOfficialPublicSummaries();
        List<WatchlistId> ids = rows.stream().map(WatchlistSummaryProjection::id).toList();
        Map<WatchlistId, List<Tag>> tagsByWatchlist = watchlistTagRepository.findTagsByWatchlistIds(ids);
        Map<WatchlistId, List<TagLink>> linksByWatchlist = watchlistTagRepository.findTagLinksByWatchlistIds(ids);
        return rows.stream()
                .map(row -> WatchlistSummary.from(
                        row,
                        false,
                        SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME,
                        false,
                        tagsByWatchlist.getOrDefault(row.id(), List.of()),
                        linksByWatchlist.getOrDefault(row.id(), List.of())
                ))
                .toList();
    }
}
