package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.usecase.user.UserBackupDocument.Preferences;
import com.imdbselector.application.usecase.user.UserBackupDocument.SubscribedWatchlistEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.SubscriptionItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class BackupPreferencesPlanner {

    record PreferencePlan(
            QueryFlavor nextQueryFlavor,
            RegionCode nextWatchRegion,
            boolean updateWatchRegion,
            Set<UserSubscription> nextSubscriptions,
            boolean replaceSubscriptions,
            boolean preferencesChanged,
            int addedStreamingCount
    ) {
    }

    record SubscribedTarget(WatchlistId watchlistId, boolean pinRequested) {
    }

    record SubscriptionPlan(List<WatchlistId> toSubscribeIds, List<SubscribedTarget> targets) {
    }

    private BackupPreferencesPlanner() {
    }

    static PreferencePlan planPreferences(
            User actor,
            Preferences backupPrefs,
            boolean overwriteConflicts
    ) {
        if (backupPrefs == null) {
            return new PreferencePlan(null, null, false, Set.of(), false, false, 0);
        }

        QueryFlavor parsedFlavor = backupPrefs.queryFlavor() == null || backupPrefs.queryFlavor().isBlank()
                ? null
                : QueryFlavor.fromString(backupPrefs.queryFlavor());
        RegionCode parsedRegion = backupPrefs.watchRegion() == null || backupPrefs.watchRegion().isBlank()
                ? null
                : RegionCode.of(backupPrefs.watchRegion());

        Set<UserSubscription> backupSubs = new LinkedHashSet<>();
        for (SubscriptionItem item : backupPrefs.subscriptions()) {
            if (item == null || item.providerId() <= 0 || item.regionCode() == null || item.regionCode().isBlank()) {
                throw new IllegalArgumentException("Invalid streaming subscription in backup");
            }
            backupSubs.add(UserSubscription.of(item.providerId(), item.regionCode()));
        }

        QueryFlavor nextFlavor = null;
        if (parsedFlavor != null) {
            if (overwriteConflicts) {
                if (parsedFlavor != actor.queryFlavor()) {
                    nextFlavor = parsedFlavor;
                }
            } else if (actor.queryFlavor() == QueryFlavor.NETFLIX_AND_CHILL && parsedFlavor != QueryFlavor.NETFLIX_AND_CHILL) {
                nextFlavor = parsedFlavor;
            }
        }

        boolean updateRegion = false;
        RegionCode nextRegion = actor.watchRegion();
        if (overwriteConflicts) {
            if (!Objects.equals(parsedRegion, actor.watchRegion())) {
                updateRegion = true;
                nextRegion = parsedRegion;
            }
        } else if (actor.watchRegion() == null && parsedRegion != null) {
            updateRegion = true;
            nextRegion = parsedRegion;
        }

        Set<UserSubscription> nextSubs = new LinkedHashSet<>();
        boolean replaceSubs = false;
        int addedSubCount = 0;
        if (overwriteConflicts) {
            if (!backupSubs.equals(actor.subscriptions())) {
                replaceSubs = true;
                nextSubs.addAll(backupSubs);
                for (UserSubscription sub : backupSubs) {
                    if (!actor.subscriptions().contains(sub)) {
                        addedSubCount++;
                    }
                }
            }
        } else if (!backupSubs.isEmpty()) {
            nextSubs.addAll(actor.subscriptions());
            for (UserSubscription sub : backupSubs) {
                if (nextSubs.size() >= UserBackupDocument.MAX_STREAMING_SUBSCRIPTIONS) {
                    break;
                }
                if (nextSubs.add(sub)) {
                    addedSubCount++;
                    replaceSubs = true;
                }
            }
        }

        boolean prefsChanged = nextFlavor != null || updateRegion;
        return new PreferencePlan(nextFlavor, nextRegion, updateRegion, nextSubs, replaceSubs, prefsChanged, addedSubCount);
    }

    static SubscriptionPlan planSubscriptions(
            UserId actorId,
            List<SubscribedWatchlistEntry> entries,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistRepository watchlistRepository
    ) {
        if (entries.isEmpty()) {
            return new SubscriptionPlan(List.of(), List.of());
        }
        Set<WatchlistId> currentSubs = new LinkedHashSet<>(subscriptionRepository.findSubscribedWatchlistIds(actorId));
        List<WatchlistId> requestedIds = entries.stream()
                .filter(Objects::nonNull)
                .map(SubscribedWatchlistEntry::watchlistId)
                .filter(Objects::nonNull)
                .distinct()
                .map(WatchlistId::new)
                .toList();
        if (requestedIds.isEmpty()) {
            return new SubscriptionPlan(List.of(), List.of());
        }
        Map<WatchlistId, Watchlist> foundById = new LinkedHashMap<>();
        for (Watchlist watchlist : watchlistRepository.findByIds(requestedIds)) {
            foundById.put(watchlist.id(), watchlist);
        }

        List<WatchlistId> toSubscribe = new ArrayList<>();
        List<SubscribedTarget> targets = new ArrayList<>();
        Set<WatchlistId> seenTargets = new LinkedHashSet<>();

        for (SubscribedWatchlistEntry entry : entries) {
            if (entry == null || entry.watchlistId() == null) {
                continue;
            }
            WatchlistId targetId = new WatchlistId(entry.watchlistId());
            if (!seenTargets.add(targetId)) {
                continue;
            }
            Watchlist watchlist = foundById.get(targetId);
            if (watchlist == null || watchlist.isDeleted() || watchlist.isOwnedBy(actorId)) {
                continue;
            }
            boolean alreadySubscribed = currentSubs.contains(watchlist.id());
            boolean allowedPublic = watchlist.visibility() == WatchlistVisibility.PUBLIC;
            if (!alreadySubscribed && !allowedPublic) {
                continue;
            }
            if (!alreadySubscribed) {
                toSubscribe.add(watchlist.id());
            }
            targets.add(new SubscribedTarget(watchlist.id(), entry.pinned()));
        }
        return new SubscriptionPlan(toSubscribe, targets);
    }
}
