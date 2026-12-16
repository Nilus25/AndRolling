package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.LegacyMigrationUserReader;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class InMemoryUserRepository implements UserRepository, LegacyMigrationUserReader {
    private final Map<UserId, User> store = new HashMap<>();

    public InMemoryUserRepository(User... initialUsers) {
        for (User user : initialUsers) {
            store.put(user.id(), copyOf(user));
        }
    }

    @Override
    public List<User> findAll() {
        return store.values().stream().map(InMemoryUserRepository::copyOf).toList();
    }

    @Override
    public Map<UserId, String> findNamesByIds(Set<UserId> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return ids.stream()
                .filter(store::containsKey)
                .collect(Collectors.toMap(id -> id, id -> store.get(id).name()));
    }

    @Override
    public Optional<User> findById(UserId id) {
        return Optional.ofNullable(store.get(id)).map(InMemoryUserRepository::copyOf);
    }

    @Override
    public Optional<User> findByName(String name) {
        return store.values().stream()
                .filter(u -> u.name().equals(name))
                .findFirst()
                .map(InMemoryUserRepository::copyOf);
    }

    @Override
    public Optional<User> findByNameIgnoreCase(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String trimmed = name.trim();
        return store.values().stream()
                .filter(u -> u.name().equalsIgnoreCase(trimmed))
                .findFirst()
                .map(InMemoryUserRepository::copyOf);
    }

    @Override
    public Optional<User> findByFriendCode(FriendCode friendCode) {
        if (friendCode == null) {
            return Optional.empty();
        }
        return store.values().stream()
                .filter(u -> friendCode.equals(u.friendCode()))
                .findFirst()
                .map(InMemoryUserRepository::copyOf);
    }

    @Override
    public void updateFriendCode(UserId userId, FriendCode friendCode) {
        User user = store.get(userId);
        if (user != null) {
            user.changeFriendCode(friendCode);
        }
    }

    @Override
    public Optional<Integer> findTokenVersionById(UserId id) {
        return Optional.ofNullable(store.get(id)).map(User::tokenVersion);
    }

    @Override
    public User save(User user) {
        store.put(user.id(), copyOf(user));
        return copyOf(user);
    }

    @Override
    public void addSeenMedia(UserId userId, MediaId mediaId, Instant seenAt) {
        User user = store.get(userId);
        if (user != null) {
            user.markAsSeen(mediaId);
        }
    }

    @Override
    public void removeSeenMedia(UserId userId, MediaId mediaId) {
        User user = store.get(userId);
        if (user != null) {
            user.unmarkAsSeen(mediaId);
        }
    }

    @Override
    public void addInProgressMedia(UserId userId, MediaId mediaId, Instant updatedAt) {
        User user = store.get(userId);
        if (user != null) {
            Set<MediaId> nextInProgress = new java.util.LinkedHashSet<>(user.inProgressMediaIds());
            nextInProgress.add(mediaId);
            store.put(userId, new User(
                    user.id(),
                    user.name(),
                    user.passwordHash(),
                    user.seenMediaIds(),
                    nextInProgress,
                    user.lastGeneratedMediaId(),
                    user.lastGeneratedAt(),
                    user.createdAt(),
                    user.queryFlavor(),
                    user.tokenVersion(),
                    user.role(),
                    user.watchRegion(),
                    user.subscriptions(),
                    user.friendCode()
            ));
        }
    }

    @Override
    public void removeInProgressMedia(UserId userId, MediaId mediaId) {
        User user = store.get(userId);
        if (user != null) {
            user.clearProgress(mediaId);
        }
    }

    @Override
    public Optional<ProgressStatus> findMediaProgress(UserId userId, MediaId mediaId) {
        User user = store.get(userId);
        if (user == null) {
            return Optional.empty();
        }
        if (user.hasSeen(mediaId)) {
            return Optional.of(ProgressStatus.SEEN);
        }
        if (user.isInProgress(mediaId)) {
            return Optional.of(ProgressStatus.IN_PROGRESS);
        }
        return Optional.empty();
    }

    @Override
    public void updateLastGenerated(UserId userId, MediaId mediaId, Instant generatedAt) {
        User user = store.get(userId);
        if (user != null) {
            user.recordGenerated(mediaId, generatedAt);
        }
    }

    @Override
    public void updateQueryFlavor(UserId userId, QueryFlavor flavor) {
        User user = store.get(userId);
        if (user != null) {
            user.changeQueryFlavor(flavor);
        }
    }

    @Override
    public int updatePasswordHashAndIncrementTokenVersion(UserId userId, String passwordHash) {
        User user = store.get(userId);
        if (user == null) {
            throw new IllegalStateException("User not found: " + userId.value());
        }
        user.changePasswordHash(passwordHash);
        user.incrementTokenVersion();
        return user.tokenVersion();
    }

    @Override
    public void incrementTokenVersion(UserId userId) {
        User user = store.get(userId);
        if (user != null) {
            user.incrementTokenVersion();
        }
    }

    @Override
    public void deleteById(UserId id) {
        store.remove(id);
    }

    @Override
    public List<AdminUserSummary> findAllAdminSummaries() {
        return store.values().stream()
                .map(u -> new AdminUserSummary(u.id(), u.name(), u.role(), u.createdAt(), u.seenMediaIds().size(), 0))
                .toList();
    }

    @Override
    public long countByRole(UserRole role) {
        return store.values().stream().filter(u -> u.role() == role).count();
    }

    @Override
    public void updateRole(UserId userId, UserRole role) {
        User user = store.get(userId);
        if (user != null) {
            user.changeRole(role);
        }
    }

    private static User copyOf(User user) {
        return new User(
                user.id(),
                user.name(),
                user.passwordHash(),
                user.seenMediaIds(),
                user.inProgressMediaIds(),
                user.lastGeneratedMediaId(),
                user.lastGeneratedAt(),
                user.createdAt(),
                user.queryFlavor(),
                user.tokenVersion(),
                user.role(),
                user.watchRegion(),
                user.subscriptions(),
                user.friendCode()
        );
    }
}
