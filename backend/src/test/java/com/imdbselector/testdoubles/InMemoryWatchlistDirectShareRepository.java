package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InMemoryWatchlistDirectShareRepository implements WatchlistDirectShareRepository {
    private final Map<String, DirectWatchlistShare> store = new LinkedHashMap<>();

    private static String key(WatchlistId watchlistId, UserId recipientUserId) {
        return watchlistId.value() + "|" + recipientUserId.value();
    }

    @Override
    public boolean isDirectlySharedWith(WatchlistId watchlistId, UserId recipientUserId) {
        if (watchlistId == null || recipientUserId == null) {
            return false;
        }
        return store.containsKey(key(watchlistId, recipientUserId));
    }

    @Override
    public Optional<WatchlistShareRole> findRole(WatchlistId watchlistId, UserId recipientUserId) {
        if (watchlistId == null || recipientUserId == null) {
            return Optional.empty();
        }
        DirectWatchlistShare share = store.get(key(watchlistId, recipientUserId));
        return share == null ? Optional.empty() : Optional.of(share.role());
    }

    @Override
    public List<DirectWatchlistShare> findByWatchlist(WatchlistId watchlistId) {
        return store.values().stream()
                .filter(s -> s.watchlistId().equals(watchlistId))
                .toList();
    }

    @Override
    public List<DirectWatchlistShare> findByRecipient(UserId recipientUserId) {
        return store.values().stream()
                .filter(s -> s.recipientUserId().equals(recipientUserId))
                .toList();
    }

    @Override
    public List<DirectWatchlistShare> findBySharedBy(UserId ownerUserId) {
        return store.values().stream()
                .filter(s -> s.sharedByUserId().equals(ownerUserId))
                .toList();
    }

    @Override
    public Map<WatchlistId, Integer> countByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        Map<WatchlistId, Integer> counts = new HashMap<>();
        for (DirectWatchlistShare share : store.values()) {
            if (watchlistIds.contains(share.watchlistId())) {
                counts.merge(share.watchlistId(), 1, Integer::sum);
            }
        }
        return counts;
    }

    @Override
    public void share(DirectWatchlistShare share) {
        String shareKey = key(share.watchlistId(), share.recipientUserId());
        DirectWatchlistShare existing = store.get(shareKey);
        if (existing == null) {
            store.put(shareKey, share);
        } else {
            store.put(shareKey, new DirectWatchlistShare(
                    existing.watchlistId(),
                    existing.recipientUserId(),
                    existing.sharedByUserId(),
                    share.role(),
                    existing.sharedAt()
            ));
        }
    }

    @Override
    public boolean updateRole(WatchlistId watchlistId, UserId recipientUserId, WatchlistShareRole role) {
        String shareKey = key(watchlistId, recipientUserId);
        DirectWatchlistShare existing = store.get(shareKey);
        if (existing == null) {
            return false;
        }
        store.put(shareKey, new DirectWatchlistShare(
                existing.watchlistId(),
                existing.recipientUserId(),
                existing.sharedByUserId(),
                role,
                existing.sharedAt()
        ));
        return true;
    }

    @Override
    public boolean revoke(WatchlistId watchlistId, UserId recipientUserId) {
        return store.remove(key(watchlistId, recipientUserId)) != null;
    }

    @Override
    public List<WatchlistId> deleteBetweenUsers(UserId firstUserId, UserId secondUserId) {
        List<WatchlistId> affected = new ArrayList<>();
        Iterator<Map.Entry<String, DirectWatchlistShare>> it = store.entrySet().iterator();
        while (it.hasNext()) {
            DirectWatchlistShare share = it.next().getValue();
            boolean match = (share.sharedByUserId().equals(firstUserId) && share.recipientUserId().equals(secondUserId))
                    || (share.sharedByUserId().equals(secondUserId) && share.recipientUserId().equals(firstUserId));
            if (match) {
                affected.add(share.watchlistId());
                it.remove();
            }
        }
        return affected;
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        store.values().removeIf(s -> s.watchlistId().equals(watchlistId));
    }

    @Override
    public void deleteAllForUser(UserId userId) {
        store.values().removeIf(s -> s.recipientUserId().equals(userId) || s.sharedByUserId().equals(userId));
    }
}
