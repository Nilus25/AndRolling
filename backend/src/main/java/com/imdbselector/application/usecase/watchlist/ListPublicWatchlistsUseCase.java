package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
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
    private final WatchlistLikeRepository likeRepository;

    public ListPublicWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            UserRepository userRepository
    ) {
        this(watchlistReadRepository, userRepository, null, null);
    }

    public ListPublicWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            UserRepository userRepository,
            WatchlistTagRepository tagRepository
    ) {
        this(watchlistReadRepository, userRepository, tagRepository, null);
    }

    public ListPublicWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            UserRepository userRepository,
            WatchlistTagRepository tagRepository,
            WatchlistLikeRepository likeRepository
    ) {
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.tagRepository = tagRepository;
        this.likeRepository = likeRepository;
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
        Set<WatchlistId> likedIds = likeRepository == null || actorId == null || watchlistIds.isEmpty()
                ? Set.of()
                : likeRepository.findLikedWatchlistIds(actorId, watchlistIds);
        return publicWatchlists.stream()
                .map(p -> WatchlistSummary.from(
                        p,
                        p.isOwnedBy(actorId),
                        ownerNames.getOrDefault(p.ownerUserId(), "Unknown"),
                        false,
                        tagsByList.getOrDefault(p.id(), List.of()),
                        tagLinksByList.getOrDefault(p.id(), List.of()))
                        .withLikes(p.likeCount(), likedIds.contains(p.id())))
                .toList();
    }
}
