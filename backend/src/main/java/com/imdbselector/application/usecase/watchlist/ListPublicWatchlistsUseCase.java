package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class ListPublicWatchlistsUseCase {
    private final WatchlistReadRepository watchlistReadRepository;
    private final UserRepository userRepository;
    private final WatchlistTagRepository tagRepository;

    public ListPublicWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            UserRepository userRepository
    ) {
        this(watchlistReadRepository, userRepository, null);
    }

    public ListPublicWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            UserRepository userRepository,
            WatchlistTagRepository tagRepository
    ) {
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.tagRepository = tagRepository;
    }

    public List<WatchlistSummary> execute(UserId userId) {
        return execute(userId, false);
    }

    public List<WatchlistSummary> execute(UserId actorId, boolean officialOnly) {
        List<WatchlistSummaryProjection> publicWatchlists = (actorId == null || officialOnly)
                ? watchlistReadRepository.findOfficialPublicSummaries()
                : watchlistReadRepository.findPublicSummaries();
        Map<UserId, String> ownerNames = WatchlistAccess.ownerNamesMapForProjections(userRepository, publicWatchlists);
        Set<WatchlistId> watchlistIds = new LinkedHashSet<>();
        publicWatchlists.forEach(p -> watchlistIds.add(p.id()));
        Map<WatchlistId, List<Tag>> tagsByList = tagRepository == null || watchlistIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagsByWatchlistIds(watchlistIds);
        Map<WatchlistId, List<TagLink>> tagLinksByList = tagRepository == null || watchlistIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagLinksByWatchlistIds(watchlistIds);
        return publicWatchlists.stream()
                .map(p -> WatchlistSummary.from(
                        p,
                        p.isOwnedBy(actorId),
                        ownerNames.getOrDefault(p.ownerUserId(), "Unknown"),
                        false,
                        tagsByList.getOrDefault(p.id(), List.of()),
                        tagLinksByList.getOrDefault(p.id(), List.of())))
                .toList();
    }
}
