package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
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

public final class GetWatchlistLibraryUseCase {
    private final WatchlistReadRepository watchlistReadRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final WatchlistRepository watchlistRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final WatchlistLikeRepository likeRepository;

    public GetWatchlistLibraryUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                virtualWatchlistReadPort,
                userRepository,
                null,
                null,
                null,
                null,
                null
        );
    }

    public GetWatchlistLibraryUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                virtualWatchlistReadPort,
                userRepository,
                friendshipRepository,
                directShareRepository,
                null,
                null,
                null
        );
    }

    public GetWatchlistLibraryUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                virtualWatchlistReadPort,
                userRepository,
                friendshipRepository,
                directShareRepository,
                roomRepository,
                null,
                null
        );
    }

    public GetWatchlistLibraryUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            WatchlistRepository watchlistRepository,
            LiveWatchlistResolver liveWatchlistResolver
    ) {
        this(
                watchlistReadRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                virtualWatchlistReadPort,
                userRepository,
                friendshipRepository,
                directShareRepository,
                roomRepository,
                watchlistRepository,
                liveWatchlistResolver,
                null
        );
    }

    public GetWatchlistLibraryUseCase(
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            WatchlistRepository watchlistRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            WatchlistLikeRepository likeRepository
    ) {
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.virtualWatchlistReadPort = Objects.requireNonNull(virtualWatchlistReadPort);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = roomRepository;
        this.watchlistRepository = watchlistRepository;
        this.liveWatchlistResolver = liveWatchlistResolver;
        this.likeRepository = likeRepository;
    }

    public WatchlistLibrary execute(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");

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
        List<WatchlistSummaryProjection> directlySharedProjections = directShareIds.isEmpty()
                ? List.of()
                : watchlistReadRepository.findSummariesByIds(directShareIds);

        Map<WatchlistId, WatchlistSummaryProjection> sharedWithMeById = new LinkedHashMap<>();
        for (WatchlistSummaryProjection projection : friendsVisible) {
            if (!projection.isOwnedBy(userId) && !projection.official()) {
                sharedWithMeById.putIfAbsent(projection.id(), projection);
            }
        }
        for (WatchlistSummaryProjection projection : directlySharedProjections) {
            if (!projection.isOwnedBy(userId) && !projection.official()) {
                sharedWithMeById.putIfAbsent(projection.id(), projection);
            }
        }
        List<WatchlistSummaryProjection> sharedWithMe = List.copyOf(sharedWithMeById.values());

        List<WatchlistId> subIds = subscriptionRepository.findSubscribedWatchlistIds(userId);
        List<WatchlistSummaryProjection> subscribed = watchlistReadRepository.findSummariesByIds(subIds).stream()
                .filter(p -> !p.isOwnedBy(userId)
                        && !p.official()
                        && p.visibility() == WatchlistVisibility.PUBLIC
                        && !sharedWithMeById.containsKey(p.id()))
                .toList();
        List<WatchlistSummaryProjection> official = watchlistReadRepository.findOfficialPublicSummaries();

        Set<WatchlistId> allIds = new LinkedHashSet<>();
        owned.forEach(p -> allIds.add(p.id()));
        sharedWithMe.forEach(p -> allIds.add(p.id()));
        subscribed.forEach(p -> allIds.add(p.id()));
        official.forEach(p -> allIds.add(p.id()));

        Set<WatchlistId> pinnedIds = pinRepository.findPinnedWatchlistIds(userId);
        Set<WatchlistId> likedIds = likeRepository == null || allIds.isEmpty()
                ? Set.of()
                : likeRepository.findLikedWatchlistIds(userId, allIds);
        Map<WatchlistId, List<Tag>> tagsByList = tagRepository.findTagsByWatchlistIds(allIds);
        Map<WatchlistId, List<TagLink>> tagLinksByList = tagRepository.findTagLinksByWatchlistIds(allIds);

        List<WatchlistId> ownedNonOfficialIds = owned.stream()
                .filter(p -> !p.official())
                .map(WatchlistSummaryProjection::id)
                .toList();
        Map<WatchlistId, Integer> directShareCounts = directShareRepository == null || ownedNonOfficialIds.isEmpty()
                ? Map.of()
                : directShareRepository.countByWatchlistIds(ownedNonOfficialIds);

        boolean actorIsAdmin = userRepository.findById(userId)
                .map(User::role)
                .filter(role -> role == UserRole.ADMIN)
                .isPresent();
        List<WatchlistId> badgeTargetIds = new ArrayList<>(ownedNonOfficialIds);
        for (WatchlistSummaryProjection projection : sharedWithMe) {
            WatchlistShareRole shareRole = directShareRoleByWatchlist.get(projection.id());
            if (shareRole == WatchlistShareRole.EDITOR
                    && projection.ownerUserId() != null
                    && friendIds.contains(projection.ownerUserId())) {
                badgeTargetIds.add(projection.id());
            }
        }
        if (actorIsAdmin) {
            for (WatchlistSummaryProjection projection : official) {
                badgeTargetIds.add(projection.id());
            }
        }
        Map<WatchlistId, Integer> pendingSuggestionCounts = roomRepository == null || badgeTargetIds.isEmpty()
                ? Map.of()
                : roomRepository.countPendingSuggestionsByWatchlists(badgeTargetIds);

        List<WatchlistSummaryProjection> allProjections = new ArrayList<>(allIds.size());
        allProjections.addAll(owned);
        allProjections.addAll(sharedWithMe);
        allProjections.addAll(subscribed);
        allProjections.addAll(official);
        Map<UserId, String> ownerNames = WatchlistAccess.ownerNamesMapForProjections(userRepository, allProjections);

        List<WatchlistId> liveIds = allProjections.stream()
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

        List<WatchlistSummary> mineSummaries = owned.stream()
                .filter(p -> !p.official())
                .map(p -> enrichLiveSummary(
                        WatchlistSummary.from(
                                p,
                                true,
                                ownerNames.getOrDefault(p.ownerUserId(), "You"),
                                pinnedIds.contains(p.id()),
                                tagsByList.getOrDefault(p.id(), List.of()),
                                tagLinksByList.getOrDefault(p.id(), List.of()),
                                false,
                                directShareCounts.getOrDefault(p.id(), 0),
                                pendingSuggestionCounts.getOrDefault(p.id(), 0)),
                        liveDefinitions,
                        resolvedLiveById,
                        userId).withLikes(p.likeCount(), likedIds.contains(p.id())))
                .sorted(Comparator.comparing(WatchlistSummary::pinned).reversed()
                        .thenComparing(WatchlistSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<WatchlistSummary> sharedWithMeSummaries = sharedWithMe.stream()
                .map(p -> {
                    WatchlistShareRole shareRole = directShareRoleByWatchlist.get(p.id());
                    boolean isCollaboratorEditor = shareRole == WatchlistShareRole.EDITOR
                            && !p.official()
                            && !p.isLiveLinked()
                            && p.ownerUserId() != null
                            && friendIds.contains(p.ownerUserId());
                    return enrichLiveSummary(
                            WatchlistSummary.from(
                                    p,
                                    false,
                                    ownerNames.getOrDefault(p.ownerUserId(), "Unknown"),
                                    pinnedIds.contains(p.id()),
                                    tagsByList.getOrDefault(p.id(), List.of()),
                                    tagLinksByList.getOrDefault(p.id(), List.of()),
                                    shareRole != null,
                                    0,
                                    isCollaboratorEditor ? pendingSuggestionCounts.getOrDefault(p.id(), 0) : 0,
                                    isCollaboratorEditor,
                                    shareRole),
                            liveDefinitions,
                            resolvedLiveById,
                            userId).withLikes(p.likeCount(), likedIds.contains(p.id()));
                })
                .sorted(Comparator.comparing(WatchlistSummary::pinned).reversed()
                        .thenComparing(WatchlistSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<WatchlistSummary> subscribedSummaries = subscribed.stream()
                .map(p -> enrichLiveSummary(
                        WatchlistSummary.from(
                                p,
                                false,
                                ownerNames.getOrDefault(p.ownerUserId(), "Unknown"),
                                pinnedIds.contains(p.id()),
                                tagsByList.getOrDefault(p.id(), List.of()),
                                tagLinksByList.getOrDefault(p.id(), List.of())),
                        liveDefinitions,
                        resolvedLiveById,
                        userId).withLikes(p.likeCount(), likedIds.contains(p.id())))
                .sorted(Comparator.comparing(WatchlistSummary::pinned).reversed()
                        .thenComparing(WatchlistSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<WatchlistSummary> officialSummaries = official.stream()
                .map(p -> WatchlistSummary.from(
                        p,
                        p.isOwnedBy(userId),
                        ownerNames.getOrDefault(p.ownerUserId(), "And... Rolling!"),
                        pinnedIds.contains(p.id()),
                        tagsByList.getOrDefault(p.id(), List.of()),
                        tagLinksByList.getOrDefault(p.id(), List.of()),
                        false,
                        0,
                        actorIsAdmin ? pendingSuggestionCounts.getOrDefault(p.id(), 0) : 0)
                        .withLikes(p.likeCount(), likedIds.contains(p.id())))
                .sorted(Comparator.comparing(WatchlistSummary::pinned).reversed()
                        .thenComparing(WatchlistSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

        Map<VirtualWatchlistKind, Integer> virtualCounts = virtualWatchlistReadPort.countByKind(userId);
        List<VirtualWatchlistSummary> virtualSummaries = List.of(
                new VirtualWatchlistSummary(
                        VirtualWatchlistKind.SEEN.slug(),
                        VirtualWatchlistKind.SEEN,
                        virtualCounts.getOrDefault(VirtualWatchlistKind.SEEN, 0)),
                new VirtualWatchlistSummary(
                        VirtualWatchlistKind.IN_PROGRESS.slug(),
                        VirtualWatchlistKind.IN_PROGRESS,
                        virtualCounts.getOrDefault(VirtualWatchlistKind.IN_PROGRESS, 0)),
                new VirtualWatchlistSummary(
                        VirtualWatchlistKind.REVIEWED.slug(),
                        VirtualWatchlistKind.REVIEWED,
                        virtualCounts.getOrDefault(VirtualWatchlistKind.REVIEWED, 0))
        );

        return new WatchlistLibrary(
                mineSummaries,
                sharedWithMeSummaries,
                subscribedSummaries,
                officialSummaries,
                virtualSummaries
        );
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

    public record VirtualWatchlistSummary(
            String id,
            VirtualWatchlistKind kind,
            int itemCount
    ) {
    }

    public record WatchlistLibrary(
            List<WatchlistSummary> mine,
            List<WatchlistSummary> sharedWithMe,
            List<WatchlistSummary> subscribed,
            List<WatchlistSummary> official,
            List<VirtualWatchlistSummary> virtualLists
    ) {
    }
}
