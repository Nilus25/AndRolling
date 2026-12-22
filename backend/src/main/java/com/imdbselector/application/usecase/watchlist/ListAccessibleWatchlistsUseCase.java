package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class ListAccessibleWatchlistsUseCase {
    private final WatchlistReadRepository watchlistReadRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRepository watchlistRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final WatchlistLikeRepository likeRepository;

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository
    ) {
        this(watchlistReadRepository, subscriptionRepository, userRepository, null, null, null, null, null, null);
    }

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository
    ) {
        this(watchlistReadRepository, subscriptionRepository, userRepository, pinRepository, tagRepository, null, null, null, null);
    }

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                userRepository,
                pinRepository,
                tagRepository,
                friendshipRepository,
                directShareRepository,
                null,
                null
        );
    }

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRepository watchlistRepository,
            LiveWatchlistResolver liveWatchlistResolver
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                userRepository,
                pinRepository,
                tagRepository,
                friendshipRepository,
                directShareRepository,
                watchlistRepository,
                liveWatchlistResolver,
                null
        );
    }

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRepository watchlistRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            WatchlistLikeRepository likeRepository
    ) {
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.pinRepository = pinRepository;
        this.tagRepository = tagRepository;
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.watchlistRepository = watchlistRepository;
        this.liveWatchlistResolver = liveWatchlistResolver;
        this.likeRepository = likeRepository;
    }

    public List<WatchlistSummary> execute(UserId userId) {
        List<WatchlistSummaryProjection> owned = watchlistReadRepository.findSummariesByOwner(userId);

        Set<UserId> friendIds = friendshipRepository == null
                ? Set.of()
                : friendshipRepository.findAcceptedFriendIds(userId);
        List<WatchlistSummaryProjection> friendsVisible = friendIds.isEmpty()
                ? List.of()
                : watchlistReadRepository.findFriendsVisibleSummariesByOwners(friendIds);

        List<DirectWatchlistShare> directShares = directShareRepository == null
                ? List.of()
                : directShareRepository.findByRecipient(userId);
        Map<WatchlistId, WatchlistShareRole> directShareRoleByWatchlist = new LinkedHashMap<>();
        for (DirectWatchlistShare share : directShares) {
            directShareRoleByWatchlist.put(share.watchlistId(), share.role());
        }
        Set<WatchlistId> directShareIds = directShareRoleByWatchlist.keySet();
        List<WatchlistSummaryProjection> directlyShared = directShareIds.isEmpty()
                ? List.of()
                : watchlistReadRepository.findSummariesByIds(directShareIds);

        List<WatchlistId> subIds = subscriptionRepository.findSubscribedWatchlistIds(userId);
        List<WatchlistSummaryProjection> subscribed = watchlistReadRepository.findSummariesByIds(subIds).stream()
                .filter(p -> !p.isOwnedBy(userId) && p.visibility() == WatchlistVisibility.PUBLIC)
                .toList();

        Map<WatchlistId, WatchlistSummaryProjection> externalById = new LinkedHashMap<>();
        for (WatchlistSummaryProjection p : friendsVisible) {
            if (!p.isOwnedBy(userId) && !p.official()) {
                externalById.putIfAbsent(p.id(), p);
            }
        }
        for (WatchlistSummaryProjection p : directlyShared) {
            if (!p.isOwnedBy(userId) && !p.official()) {
                externalById.putIfAbsent(p.id(), p);
            }
        }
        for (WatchlistSummaryProjection p : subscribed) {
            externalById.putIfAbsent(p.id(), p);
        }

        List<WatchlistSummaryProjection> combined = new ArrayList<>(owned.size() + externalById.size());
        combined.addAll(owned);
        combined.addAll(externalById.values());
        Map<UserId, String> ownerNames = WatchlistAccess.ownerNamesMapForProjections(userRepository, combined);

        Set<WatchlistId> pinnedIds = pinRepository == null
                ? Set.of()
                : pinRepository.findPinnedWatchlistIds(userId);
        List<WatchlistId> allIds = combined.stream().map(WatchlistSummaryProjection::id).toList();
        Map<WatchlistId, List<Tag>> tagsByList = tagRepository == null
                ? Map.of()
                : tagRepository.findTagsByWatchlistIds(allIds);
        Map<WatchlistId, List<TagLink>> tagLinksByList = tagRepository == null
                ? Map.of()
                : tagRepository.findTagLinksByWatchlistIds(allIds);
        Set<WatchlistId> likedIds = likeRepository == null || allIds.isEmpty()
                ? Set.of()
                : likeRepository.findLikedWatchlistIds(userId, allIds);

        List<WatchlistId> liveIds = combined.stream()
                .filter(WatchlistSummaryProjection::isLiveLinked)
                .map(WatchlistSummaryProjection::id)
                .distinct()
                .toList();
        Map<WatchlistId, LiveWatchlistDefinition> liveDefinitions =
                watchlistRepository == null || liveWatchlistResolver == null || liveIds.isEmpty()
                        ? Map.of()
                        : watchlistRepository.findLiveDefinitionsByWatchlistIds(liveIds);
        Map<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> resolvedLiveById =
                liveDefinitions.isEmpty()
                        ? Map.of()
                        : liveWatchlistResolver.resolveBatch(liveDefinitions, userId);

        List<WatchlistSummary> result = new ArrayList<>(combined.size());
        for (WatchlistSummaryProjection p : owned) {
            result.add(enrichLiveSummary(
                    WatchlistSummary.from(
                            p,
                            true,
                            ownerNames.getOrDefault(p.ownerUserId(), "You"),
                            pinnedIds.contains(p.id()),
                            tagsByList.getOrDefault(p.id(), List.of()),
                            tagLinksByList.getOrDefault(p.id(), List.of())),
                    liveDefinitions,
                    resolvedLiveById,
                    userId).withLikes(p.likeCount(), likedIds.contains(p.id())));
        }
        for (WatchlistSummaryProjection p : externalById.values()) {
            WatchlistShareRole shareRole = directShareRoleByWatchlist.get(p.id());
            boolean isCollaboratorEditor = shareRole == WatchlistShareRole.EDITOR
                    && !p.official()
                    && !p.isLiveLinked()
                    && p.ownerUserId() != null
                    && friendIds.contains(p.ownerUserId());
            result.add(enrichLiveSummary(
                    WatchlistSummary.from(
                            p,
                            false,
                            ownerNames.getOrDefault(p.ownerUserId(), "Unknown"),
                            pinnedIds.contains(p.id()),
                            tagsByList.getOrDefault(p.id(), List.of()),
                            tagLinksByList.getOrDefault(p.id(), List.of()),
                            shareRole != null,
                            0,
                            0,
                            isCollaboratorEditor,
                            shareRole),
                    liveDefinitions,
                    resolvedLiveById,
                    userId).withLikes(p.likeCount(), likedIds.contains(p.id())));
        }
        result.sort(Comparator.comparing(WatchlistSummary::pinned).reversed());
        return result;
    }

    private WatchlistSummary enrichLiveSummary(
            WatchlistSummary summary,
            Map<WatchlistId, LiveWatchlistDefinition> liveDefinitions,
            Map<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> resolvedLiveById,
            UserId actorId
    ) {
        if (!summary.liveLinked() || liveWatchlistResolver == null) {
            return summary;
        }
        LiveWatchlistDefinition definition = liveDefinitions.get(summary.id());
        LiveWatchlistResolver.ResolvedLiveWatchlist resolved = resolvedLiveById.get(summary.id());
        if (definition == null || resolved == null) {
            return summary;
        }
        int itemCount = liveWatchlistResolver.countItems(resolved, definition, actorId);
        return summary.withLiveMetadata(
                definition.operator(),
                resolved.sourceViews(),
                itemCount,
                resolved.unavailableSourceCount()
        );
    }
}
