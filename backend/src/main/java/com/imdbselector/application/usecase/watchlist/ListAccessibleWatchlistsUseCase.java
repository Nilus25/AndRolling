package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Tag;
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

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository
    ) {
        this(watchlistReadRepository, subscriptionRepository, userRepository, null, null, null, null);
    }

    public ListAccessibleWatchlistsUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository
    ) {
        this(watchlistReadRepository, subscriptionRepository, userRepository, pinRepository, tagRepository, null, null);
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
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.pinRepository = pinRepository;
        this.tagRepository = tagRepository;
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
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

        List<WatchlistSummary> result = new ArrayList<>(combined.size());
        for (WatchlistSummaryProjection p : owned) {
            result.add(WatchlistSummary.from(
                    p,
                    true,
                    ownerNames.getOrDefault(p.ownerUserId(), "You"),
                    pinnedIds.contains(p.id()),
                    tagsByList.getOrDefault(p.id(), List.of()),
                    tagLinksByList.getOrDefault(p.id(), List.of())));
        }
        for (WatchlistSummaryProjection p : externalById.values()) {
            WatchlistShareRole shareRole = directShareRoleByWatchlist.get(p.id());
            boolean isCollaboratorEditor = shareRole == WatchlistShareRole.EDITOR
                    && !p.official()
                    && p.ownerUserId() != null
                    && friendIds.contains(p.ownerUserId());
            result.add(WatchlistSummary.from(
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
                    shareRole));
        }
        result.sort(Comparator.comparing(WatchlistSummary::pinned).reversed());
        return result;
    }
}
