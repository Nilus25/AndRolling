package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryWatchlistRepository implements WatchlistRepository, WatchlistReadRepository {
    private final Map<WatchlistId, Watchlist> store = new HashMap<>();

    public InMemoryWatchlistRepository(Watchlist... initialWatchlists) {
        for (Watchlist watchlist : initialWatchlists) {
            store.put(watchlist.id(), watchlist);
        }
    }

    @Override
    public List<Watchlist> findByOwner(UserId ownerUserId) {
        return store.values().stream()
                .filter(w -> !w.isDeleted() && w.isOwnedBy(ownerUserId))
                .toList();
    }

    @Override
    public List<Watchlist> findByIds(Collection<WatchlistId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .map(store::get)
                .filter(w -> w != null && !w.isDeleted())
                .toList();
    }

    @Override
    public List<Watchlist> findPublicWatchlists() {
        return store.values().stream()
                .filter(w -> !w.isDeleted() && w.visibility() == WatchlistVisibility.PUBLIC)
                .toList();
    }

    @Override
    public List<WatchlistSummaryProjection> findSummariesByOwner(UserId ownerUserId) {
        return findByOwner(ownerUserId).stream().map(InMemoryWatchlistRepository::toProjection).toList();
    }

    @Override
    public List<WatchlistSummaryProjection> findSummariesByIds(Collection<WatchlistId> ids) {
        return findByIds(ids).stream().map(InMemoryWatchlistRepository::toProjection).toList();
    }

    @Override
    public List<WatchlistSummaryProjection> findPublicSummaries() {
        return findPublicWatchlists().stream().map(InMemoryWatchlistRepository::toProjection).toList();
    }

    @Override
    public List<WatchlistSummaryProjection> findOfficialPublicSummaries() {
        return store.values().stream()
                .filter(w -> !w.isDeleted() && w.visibility() == WatchlistVisibility.PUBLIC && w.official())
                .map(InMemoryWatchlistRepository::toProjection)
                .toList();
    }

    @Override
    public List<WatchlistSummaryProjection> findFriendsVisibleSummariesByOwners(Collection<UserId> ownerUserIds) {
        if (ownerUserIds == null || ownerUserIds.isEmpty()) {
            return List.of();
        }
        return store.values().stream()
                .filter(w -> !w.isDeleted()
                        && !w.official()
                        && w.visibility() == WatchlistVisibility.FRIENDS
                        && w.ownerUserId() != null
                        && ownerUserIds.contains(w.ownerUserId()))
                .map(InMemoryWatchlistRepository::toProjection)
                .toList();
    }

    @Override
    public Optional<Watchlist> findById(WatchlistId id) {
        return Optional.ofNullable(store.get(id)).filter(w -> !w.isDeleted());
    }

    @Override
    public Optional<Watchlist> findByIdIncludingDeleted(WatchlistId id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<WatchlistId> findExpiredDeletedIds(Instant cutoff) {
        return store.values().stream()
                .filter(w -> w.isDeleted() && !w.deletedAt().isAfter(cutoff))
                .map(Watchlist::id)
                .toList();
    }

    @Override
    public Optional<Watchlist> findByOwnerAndName(UserId ownerUserId, String name) {
        return store.values().stream()
                .filter(w -> !w.isDeleted()
                        && w.isOwnedBy(ownerUserId)
                        && w.name().equalsIgnoreCase(name))
                .findFirst();
    }

    @Override
    public Optional<Watchlist> findByShareCode(String shareCode) {
        return store.values().stream()
                .filter(w -> !w.isDeleted() && shareCode != null && shareCode.equals(w.shareCode()))
                .findFirst();
    }

    @Override
    public Watchlist save(Watchlist watchlist) {
        store.put(watchlist.id(), watchlist);
        return watchlist;
    }

    @Override
    public void updateVisibility(WatchlistId id, WatchlistVisibility visibility, String shareCode, Instant updatedAt) {
        Watchlist existing = store.get(id);
        if (existing != null) {
            existing.changeVisibility(visibility, shareCode, updatedAt);
        }
    }

    @Override
    public void deleteById(WatchlistId id) {
        store.remove(id);
    }

    private static WatchlistSummaryProjection toProjection(Watchlist w) {
        return new WatchlistSummaryProjection(
                w.id(),
                w.ownerUserId(),
                w.name(),
                w.visibility(),
                w.shareCode(),
                w.mediaItemIds().size(),
                w.createdAt(),
                w.updatedAt(),
                w.official()
        );
    }

    @Override
    public long countAll() {
        return store.size();
    }

    @Override
    public long countOfficial() {
        return store.values().stream().filter(Watchlist::official).count();
    }
}
