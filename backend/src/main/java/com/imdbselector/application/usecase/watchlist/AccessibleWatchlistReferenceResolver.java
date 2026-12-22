package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.exception.InvalidQueryException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class AccessibleWatchlistReferenceResolver {
    public static final int MAX_LIST_PREDICATES = 10;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistReadRepository watchlistReadRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;

    public AccessibleWatchlistReferenceResolver(
            WatchlistRepository watchlistRepository,
            WatchlistReadRepository watchlistReadRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            LiveWatchlistResolver liveWatchlistResolver
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.watchlistReadRepository = Objects.requireNonNull(watchlistReadRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.liveWatchlistResolver = Objects.requireNonNull(liveWatchlistResolver);
    }

    public static Set<String> collectAllRefs(FilterCriteria criteria) {
        if (criteria == null) {
            return Set.of();
        }
        Set<String> refs = new LinkedHashSet<>();
        refs.addAll(criteria.includeLists());
        refs.addAll(criteria.excludeLists());
        if (criteria.compiledQuery() != null) {
            refs.addAll(criteria.compiledQuery().extractListRefs());
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String ref : refs) {
            String key = MediaEvaluationContext.normalizeListRefKey(ref);
            if (!key.isEmpty()) {
                normalized.add(key);
            }
        }
        if (normalized.size() > MAX_LIST_PREDICATES) {
            throw new InvalidQueryException(
                    "Filter exceeds maximum of " + MAX_LIST_PREDICATES + " cross-list references");
        }
        return normalized;
    }

    public Map<String, WatchlistTarget> resolveForSql(FilterCriteria criteria, UserId actorId) {
        Set<String> normalizedRefs = collectAllRefs(criteria);
        if (normalizedRefs.isEmpty()) {
            return Map.of();
        }

        Map<String, WatchlistTarget> resolved = new HashMap<>(normalizedRefs.size());
        Set<String> unresolvedNamesOrUuids = new LinkedHashSet<>();
        for (String key : normalizedRefs) {
            Optional<VirtualWatchlistKind> virtualKind = VirtualWatchlistKind.tryParseQuerySlug(key);
            if (virtualKind.isPresent()) {
                resolved.put(key, actorId == null ? WatchlistTarget.EMPTY : new WatchlistTarget.Virtual(virtualKind.get()));
            } else {
                unresolvedNamesOrUuids.add(key);
            }
        }

        if (unresolvedNamesOrUuids.isEmpty()) {
            return Map.copyOf(resolved);
        }

        Set<UserId> friendIds = actorId == null || friendshipRepository == null
                ? Set.of()
                : friendshipRepository.findAcceptedFriendIds(actorId);
        Set<WatchlistId> directShareIds = actorId == null || directShareRepository == null
                ? Set.of()
                : directShareRepository.findByRecipient(actorId).stream()
                        .map(DirectWatchlistShare::watchlistId)
                        .collect(Collectors.toSet());

        Map<String, WatchlistSummaryProjection> byLowerNamePriority = buildAccessibleNameIndex(actorId, friendIds, directShareIds);
        Map<WatchlistId, WatchlistSummaryProjection> indexedById = new HashMap<>();
        for (WatchlistSummaryProjection projection : byLowerNamePriority.values()) {
            indexedById.put(projection.id(), projection);
        }

        Map<String, WatchlistId> matchedIdByKey = new HashMap<>();
        Set<WatchlistId> liveIdsToResolve = new LinkedHashSet<>();
        List<WatchlistId> directUuidLookups = new ArrayList<>();
        Map<String, WatchlistId> uuidKeys = new HashMap<>();

        for (String key : unresolvedNamesOrUuids) {
            Optional<UUID> parsedUuid = tryParseUuid(key);
            if (parsedUuid.isPresent()) {
                WatchlistId candidateId = new WatchlistId(parsedUuid.get());
                WatchlistSummaryProjection indexed = indexedById.get(candidateId);
                if (indexed != null) {
                    matchedIdByKey.put(key, indexed.id());
                    if (indexed.isLiveLinked()) {
                        liveIdsToResolve.add(indexed.id());
                    }
                } else {
                    uuidKeys.put(key, candidateId);
                    directUuidLookups.add(candidateId);
                }
                continue;
            }
            WatchlistSummaryProjection matched = byLowerNamePriority.get(key);
            if (matched != null) {
                matchedIdByKey.put(key, matched.id());
                if (matched.isLiveLinked()) {
                    liveIdsToResolve.add(matched.id());
                }
            } else {
                resolved.put(key, WatchlistTarget.EMPTY);
            }
        }

        if (!directUuidLookups.isEmpty()) {
            Map<WatchlistId, Watchlist> fetchedById = watchlistRepository.findByIds(directUuidLookups).stream()
                    .collect(Collectors.toMap(Watchlist::id, w -> w, (a, b) -> a));
            for (Map.Entry<String, WatchlistId> entry : uuidKeys.entrySet()) {
                Watchlist candidate = fetchedById.get(entry.getValue());
                if (candidate != null && !candidate.isDeleted() && canView(candidate, actorId, friendIds, directShareIds)) {
                    if (candidate.isLiveLinked()) {
                        WatchlistTarget dynamicTarget = liveWatchlistResolver
                                .resolve(candidate.liveDefinition(), actorId)
                                .effectiveTarget();
                        resolved.put(entry.getKey(), dynamicTarget);
                    } else {
                        resolved.put(entry.getKey(), new WatchlistTarget.Persisted(candidate.id()));
                    }
                } else {
                    resolved.put(entry.getKey(), WatchlistTarget.EMPTY);
                }
            }
        }

        Map<WatchlistId, WatchlistTarget> resolvedLiveTargets = Map.of();
        if (!liveIdsToResolve.isEmpty()) {
            Map<WatchlistId, com.imdbselector.domain.valueobject.LiveWatchlistDefinition> liveDefs =
                    watchlistRepository.findLiveDefinitionsByWatchlistIds(liveIdsToResolve);
            Map<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> batchResolved =
                    liveWatchlistResolver.resolveBatch(liveDefs, actorId);
            Map<WatchlistId, WatchlistTarget> tmp = new HashMap<>(batchResolved.size());
            for (Map.Entry<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> entry : batchResolved.entrySet()) {
                tmp.put(entry.getKey(), entry.getValue().effectiveTarget());
            }
            resolvedLiveTargets = tmp;
        }

        for (Map.Entry<String, WatchlistId> entry : matchedIdByKey.entrySet()) {
            WatchlistId id = entry.getValue();
            if (resolvedLiveTargets.containsKey(id)) {
                resolved.put(entry.getKey(), resolvedLiveTargets.get(id));
            } else {
                resolved.put(entry.getKey(), new WatchlistTarget.Persisted(id));
            }
        }

        return Map.copyOf(resolved);
    }

    public Map<String, Set<MediaId>> resolveForDomain(FilterCriteria criteria, UserId actorId) {
        Map<String, WatchlistTarget> sqlTargets = resolveForSql(criteria, actorId);
        if (sqlTargets.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<MediaId>> result = new HashMap<>(sqlTargets.size());
        for (Map.Entry<String, WatchlistTarget> entry : sqlTargets.entrySet()) {
            List<MediaId> ids = liveWatchlistResolver.resolveTargetMediaIds(entry.getValue(), actorId);
            result.put(entry.getKey(), Set.copyOf(ids));
        }
        return Map.copyOf(result);
    }

    private Map<String, WatchlistSummaryProjection> buildAccessibleNameIndex(
            UserId actorId,
            Set<UserId> friendIds,
            Set<WatchlistId> directShareIds
    ) {
        Map<String, WatchlistSummaryProjection> index = new LinkedHashMap<>();
        if (actorId == null) {
            List<WatchlistSummaryProjection> publicLists = watchlistReadRepository.findPublicSummaries();
            for (WatchlistSummaryProjection projection : publicLists) {
                if (!projection.official()) {
                    index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
                }
            }
            for (WatchlistSummaryProjection projection : publicLists) {
                if (projection.official()) {
                    index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
                }
            }
            return index;
        }

        List<WatchlistSummaryProjection> owned = watchlistReadRepository.findSummariesByOwner(actorId);
        for (WatchlistSummaryProjection projection : owned) {
            if (!projection.official()) {
                index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
            }
        }

        List<WatchlistSummaryProjection> friendsVisible = friendIds.isEmpty()
                ? List.of()
                : watchlistReadRepository.findFriendsVisibleSummariesByOwners(friendIds);
        for (WatchlistSummaryProjection projection : friendsVisible) {
            if (!projection.isOwnedBy(actorId) && !projection.official()) {
                index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
            }
        }
        if (!directShareIds.isEmpty()) {
            for (WatchlistSummaryProjection projection : watchlistReadRepository.findSummariesByIds(directShareIds)) {
                if (!projection.isOwnedBy(actorId) && !projection.official()) {
                    index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
                }
            }
        }

        List<WatchlistId> subIds = subscriptionRepository.findSubscribedWatchlistIds(actorId);
        if (!subIds.isEmpty()) {
            for (WatchlistSummaryProjection projection : watchlistReadRepository.findSummariesByIds(subIds)) {
                if (!projection.isOwnedBy(actorId)
                        && !projection.official()
                        && projection.visibility() == WatchlistVisibility.PUBLIC) {
                    index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
                }
            }
        }

        for (WatchlistSummaryProjection projection : watchlistReadRepository.findOfficialPublicSummaries()) {
            index.putIfAbsent(projection.name().trim().toLowerCase(Locale.ROOT), projection);
        }
        return index;
    }

    private static boolean canView(
            Watchlist watchlist,
            UserId actorId,
            Set<UserId> friendIds,
            Set<WatchlistId> directShareIds
    ) {
        boolean isFriend = actorId != null
                && watchlist.ownerUserId() != null
                && friendIds.contains(watchlist.ownerUserId());
        boolean directlyShared = actorId != null && directShareIds.contains(watchlist.id());
        return watchlist.canBeViewedBy(actorId, isFriend, directlyShared);
    }

    private static Optional<UUID> tryParseUuid(String raw) {
        if (raw == null || raw.length() != 36) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(raw));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
