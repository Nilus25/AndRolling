package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class LiveWatchlistResolver {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final VirtualWatchlistReadPort virtualWatchlistReadPort;
    private final UserRepository userRepository;
    private final WatchlistQueryReadPort watchlistQueryReadPort;

    public LiveWatchlistResolver(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            UserRepository userRepository,
            WatchlistQueryReadPort watchlistQueryReadPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.virtualWatchlistReadPort = virtualWatchlistReadPort;
        this.userRepository = userRepository;
        this.watchlistQueryReadPort = watchlistQueryReadPort;
    }

    public record LiveSourceView(
            String kind,
            String id,
            String label,
            String ownerName,
            boolean available
    ) {
        public static LiveSourceView unavailable() {
            return new LiveSourceView("UNAVAILABLE", null, null, null, false);
        }
    }

    public record ResolvedLiveWatchlist(
            WatchlistTarget effectiveTarget,
            int unavailableSourceCount,
            List<LiveSourceView> sourceViews
    ) {
    }

    public ResolvedLiveWatchlist resolve(LiveWatchlistDefinition definition, UserId actorId) {
        Objects.requireNonNull(definition, "definition must not be null");
        Set<UserId> friendIds = loadFriendIds(actorId);
        Set<WatchlistId> directShareIds = loadDirectShareIds(actorId);
        Map<WatchlistId, Watchlist> sourcesById = loadPersistedSources(definition.persistedSourceIds());
        return resolveWithContext(definition, actorId, friendIds, directShareIds, sourcesById, null);
    }

    public Map<WatchlistId, ResolvedLiveWatchlist> resolveBatch(
            Map<WatchlistId, LiveWatchlistDefinition> definitionsById,
            UserId actorId
    ) {
        if (definitionsById == null || definitionsById.isEmpty()) {
            return Map.of();
        }
        Set<WatchlistId> allSourceIds = new LinkedHashSet<>();
        for (LiveWatchlistDefinition definition : definitionsById.values()) {
            allSourceIds.addAll(definition.persistedSourceIds());
        }
        Set<UserId> friendIds = loadFriendIds(actorId);
        Set<WatchlistId> directShareIds = loadDirectShareIds(actorId);
        Map<WatchlistId, Watchlist> sourcesById = loadPersistedSources(allSourceIds);
        Set<UserId> ownerIds = new HashSet<>();
        for (Watchlist source : sourcesById.values()) {
            if (source.ownerUserId() != null) {
                ownerIds.add(source.ownerUserId());
            }
        }
        Map<UserId, String> ownerNames = userRepository == null || ownerIds.isEmpty()
                ? Map.of()
                : userRepository.findNamesByIds(ownerIds);

        Map<WatchlistId, ResolvedLiveWatchlist> results = new HashMap<>(definitionsById.size());
        for (Map.Entry<WatchlistId, LiveWatchlistDefinition> entry : definitionsById.entrySet()) {
            results.put(
                    entry.getKey(),
                    resolveWithContext(entry.getValue(), actorId, friendIds, directShareIds, sourcesById, ownerNames)
            );
        }
        return Map.copyOf(results);
    }

    public List<MediaId> resolveMediaIds(Watchlist watchlist, UserId actorId) {
        Objects.requireNonNull(watchlist, "watchlist must not be null");
        if (!watchlist.isLiveLinked()) {
            return watchlist.mediaItemIds();
        }
        LiveWatchlistDefinition definition = watchlist.liveDefinition();
        Set<UserId> friendIds = loadFriendIds(actorId);
        Set<WatchlistId> directShareIds = loadDirectShareIds(actorId);
        Map<WatchlistId, Watchlist> sourcesById = loadPersistedSources(definition.persistedSourceIds());

        List<Optional<List<MediaId>>> sourceMediaLists = new ArrayList<>(definition.sources().size());
        for (LiveWatchlistSource source : definition.sources()) {
            switch (source) {
                case LiveWatchlistSource.Missing ignored -> sourceMediaLists.add(Optional.empty());
                case LiveWatchlistSource.Virtual virtual -> {
                    if (actorId == null || virtualWatchlistReadPort == null) {
                        sourceMediaLists.add(Optional.empty());
                    } else {
                        sourceMediaLists.add(Optional.of(virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind())));
                    }
                }
                case LiveWatchlistSource.Persisted persisted -> {
                    Watchlist candidate = sourcesById.get(persisted.watchlistId());
                    if (isAccessibleStaticSource(candidate, actorId, friendIds, directShareIds)) {
                        sourceMediaLists.add(Optional.of(candidate.mediaItemIds()));
                    } else {
                        sourceMediaLists.add(Optional.empty());
                    }
                }
            }
        }
        return watchlist.resolveLiveMediaIds(sourceMediaLists);
    }

    public int countItems(ResolvedLiveWatchlist resolved, LiveWatchlistDefinition definition, UserId actorId) {
        if (resolved == null || resolved.effectiveTarget() instanceof WatchlistTarget.Empty) {
            return 0;
        }
        if (watchlistQueryReadPort != null) {
            return watchlistQueryReadPort.countTargetItems(resolved.effectiveTarget(), actorId);
        }
        return resolveTargetMediaIds(resolved.effectiveTarget(), actorId).size();
    }

    public List<MediaId> resolveTargetMediaIds(WatchlistTarget target, UserId actorId) {
        if (target == null) {
            return List.of();
        }
        return switch (target) {
            case WatchlistTarget.Empty ignored -> List.of();
            case WatchlistTarget.Persisted persisted -> watchlistRepository.findById(persisted.id())
                    .map(Watchlist::mediaItemIds)
                    .orElse(List.of());
            case WatchlistTarget.Virtual virtual -> actorId == null || virtualWatchlistReadPort == null
                    ? List.of()
                    : virtualWatchlistReadPort.findMediaIds(actorId, virtual.kind());
            case WatchlistTarget.Dynamic dynamic -> computeDynamicMediaIds(dynamic, actorId);
        };
    }

    private List<MediaId> computeDynamicMediaIds(WatchlistTarget.Dynamic dynamic, UserId actorId) {
        List<List<MediaId>> sourceLists = new ArrayList<>(dynamic.sources().size());
        for (WatchlistTarget source : dynamic.sources()) {
            sourceLists.add(resolveTargetMediaIds(source, actorId));
        }
        if (sourceLists.isEmpty()) {
            return List.of();
        }
        if (dynamic.operator() == LiveWatchlistOperator.UNION) {
            Set<MediaId> combined = new LinkedHashSet<>();
            for (List<MediaId> ids : sourceLists) {
                combined.addAll(ids);
            }
            return List.copyOf(combined);
        }
        if (dynamic.operator() == LiveWatchlistOperator.INTERSECTION) {
            List<MediaId> first = sourceLists.get(0);
            List<Set<MediaId>> others = new ArrayList<>(sourceLists.size() - 1);
            for (int i = 1; i < sourceLists.size(); i++) {
                others.add(new HashSet<>(sourceLists.get(i)));
            }
            Set<MediaId> result = new LinkedHashSet<>();
            for (MediaId id : first) {
                boolean inAll = true;
                for (Set<MediaId> other : others) {
                    if (!other.contains(id)) {
                        inAll = false;
                        break;
                    }
                }
                if (inAll) {
                    result.add(id);
                }
            }
            return List.copyOf(result);
        }
        if (sourceLists.size() < 2) {
            return List.of();
        }
        Set<MediaId> excluded = new HashSet<>(sourceLists.get(1));
        Set<MediaId> result = new LinkedHashSet<>();
        for (MediaId id : sourceLists.get(0)) {
            if (!excluded.contains(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    private ResolvedLiveWatchlist resolveWithContext(
            LiveWatchlistDefinition definition,
            UserId actorId,
            Set<UserId> friendIds,
            Set<WatchlistId> directShareIds,
            Map<WatchlistId, Watchlist> sourcesById,
            Map<UserId, String> preloadedOwnerNames
    ) {
        List<WatchlistTarget> accessibleTargets = new ArrayList<>(definition.sources().size());
        List<LiveSourceView> sourceViews = new ArrayList<>(definition.sources().size());
        List<Watchlist> accessiblePersisted = new ArrayList<>();
        int unavailableCount = 0;

        for (LiveWatchlistSource source : definition.sources()) {
            switch (source) {
                case LiveWatchlistSource.Missing ignored -> unavailableCount++;
                case LiveWatchlistSource.Virtual virtual -> {
                    if (actorId == null) {
                        unavailableCount++;
                    } else {
                        accessibleTargets.add(new WatchlistTarget.Virtual(virtual.kind()));
                    }
                }
                case LiveWatchlistSource.Persisted persisted -> {
                    Watchlist candidate = sourcesById.get(persisted.watchlistId());
                    if (isAccessibleStaticSource(candidate, actorId, friendIds, directShareIds)) {
                        accessibleTargets.add(new WatchlistTarget.Persisted(candidate.id()));
                        accessiblePersisted.add(candidate);
                    } else {
                        unavailableCount++;
                    }
                }
            }
        }

        Map<UserId, String> ownerNames = preloadedOwnerNames;
        if (ownerNames == null) {
            ownerNames = accessiblePersisted.isEmpty() || userRepository == null
                    ? Map.of()
                    : WatchlistAccess.ownerNamesMap(userRepository, accessiblePersisted);
        }

        for (LiveWatchlistSource source : definition.sources()) {
            switch (source) {
                case LiveWatchlistSource.Missing ignored -> sourceViews.add(LiveSourceView.unavailable());
                case LiveWatchlistSource.Virtual virtual -> {
                    if (actorId == null) {
                        sourceViews.add(LiveSourceView.unavailable());
                    } else {
                        sourceViews.add(new LiveSourceView(
                                "VIRTUAL",
                                virtual.kind().slug(),
                                virtual.kind().defaultDisplayName(),
                                null,
                                true
                        ));
                    }
                }
                case LiveWatchlistSource.Persisted persisted -> {
                    Watchlist candidate = sourcesById.get(persisted.watchlistId());
                    if (isAccessibleStaticSource(candidate, actorId, friendIds, directShareIds)) {
                        String ownerName = candidate.official()
                                ? SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME
                                : ownerNames.getOrDefault(candidate.ownerUserId(), "Unknown");
                        sourceViews.add(new LiveSourceView(
                                "PERSISTED",
                                candidate.id().value().toString(),
                                candidate.name(),
                                ownerName,
                                true
                        ));
                    } else {
                        sourceViews.add(LiveSourceView.unavailable());
                    }
                }
            }
        }

        WatchlistTarget effectiveTarget = computeEffectiveTarget(
                definition.operator(),
                accessibleTargets,
                unavailableCount
        );
        return new ResolvedLiveWatchlist(effectiveTarget, unavailableCount, List.copyOf(sourceViews));
    }

    private static WatchlistTarget computeEffectiveTarget(
            LiveWatchlistOperator operator,
            List<WatchlistTarget> accessibleTargets,
            int unavailableCount
    ) {
        if (operator == LiveWatchlistOperator.UNION) {
            if (accessibleTargets.isEmpty()) {
                return WatchlistTarget.EMPTY;
            }
            if (accessibleTargets.size() == 1) {
                return accessibleTargets.get(0);
            }
            return new WatchlistTarget.Dynamic(LiveWatchlistOperator.UNION, accessibleTargets);
        }
        if (unavailableCount > 0 || accessibleTargets.size() < operator.minSources()) {
            return WatchlistTarget.EMPTY;
        }
        return new WatchlistTarget.Dynamic(operator, accessibleTargets);
    }

    private static boolean isAccessibleStaticSource(
            Watchlist candidate,
            UserId actorId,
            Set<UserId> friendIds,
            Set<WatchlistId> directShareIds
    ) {
        if (candidate == null || candidate.isDeleted() || candidate.isLiveLinked()) {
            return false;
        }
        boolean isFriend = actorId != null
                && candidate.ownerUserId() != null
                && friendIds.contains(candidate.ownerUserId());
        boolean directlyShared = actorId != null && directShareIds.contains(candidate.id());
        return candidate.canBeViewedBy(actorId, isFriend, directlyShared);
    }

    private Set<UserId> loadFriendIds(UserId actorId) {
        if (actorId == null || friendshipRepository == null) {
            return Set.of();
        }
        return friendshipRepository.findAcceptedFriendIds(actorId);
    }

    private Set<WatchlistId> loadDirectShareIds(UserId actorId) {
        if (actorId == null || directShareRepository == null) {
            return Set.of();
        }
        return directShareRepository.findByRecipient(actorId).stream()
                .map(DirectWatchlistShare::watchlistId)
                .collect(Collectors.toSet());
    }

    private Map<WatchlistId, Watchlist> loadPersistedSources(java.util.Collection<WatchlistId> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return Map.of();
        }
        return watchlistRepository.findByIds(sourceIds).stream()
                .collect(Collectors.toMap(Watchlist::id, w -> w, (a, b) -> a));
    }
}
