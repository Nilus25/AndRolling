package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.valueobject.UserId;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class InMemoryFriendshipRepository implements FriendshipRepository {
    private final Map<String, Friendship> store = new HashMap<>();

    private static String key(UserId first, UserId second) {
        UserId low = Friendship.lowOf(first, second);
        UserId high = Friendship.highOf(first, second);
        return low.value() + "|" + high.value();
    }

    private static Friendship copyOf(Friendship friendship) {
        return new Friendship(
                friendship.userLowId(),
                friendship.userHighId(),
                friendship.requesterId(),
                friendship.status(),
                friendship.createdAt(),
                friendship.respondedAt()
        );
    }

    @Override
    public Optional<Friendship> findBetween(UserId first, UserId second) {
        if (first == null || second == null || first.equals(second)) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(key(first, second))).map(InMemoryFriendshipRepository::copyOf);
    }

    @Override
    public boolean areFriends(UserId first, UserId second) {
        return findBetween(first, second).map(Friendship::isAccepted).orElse(false);
    }

    @Override
    public List<Friendship> findAllForUser(UserId userId) {
        return store.values().stream()
                .filter(f -> f.involves(userId))
                .map(InMemoryFriendshipRepository::copyOf)
                .toList();
    }

    @Override
    public Set<UserId> findAcceptedFriendIds(UserId userId) {
        Set<UserId> ids = new LinkedHashSet<>();
        for (Friendship friendship : store.values()) {
            if (friendship.isAccepted() && friendship.involves(userId)) {
                ids.add(friendship.otherUser(userId));
            }
        }
        return ids;
    }

    @Override
    public long countAcceptedForUser(UserId userId) {
        return store.values().stream()
                .filter(f -> f.isAccepted() && f.involves(userId))
                .count();
    }

    @Override
    public long countPendingOutgoingForUser(UserId userId) {
        return store.values().stream()
                .filter(f -> f.isOutgoingFrom(userId))
                .count();
    }

    @Override
    public Friendship save(Friendship friendship) {
        store.put(key(friendship.userLowId(), friendship.userHighId()), copyOf(friendship));
        return copyOf(friendship);
    }

    @Override
    public boolean deleteBetween(UserId first, UserId second) {
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        return store.remove(key(first, second)) != null;
    }

    @Override
    public void deleteAllForUser(UserId userId) {
        store.values().removeIf(f -> f.involves(userId));
    }
}
