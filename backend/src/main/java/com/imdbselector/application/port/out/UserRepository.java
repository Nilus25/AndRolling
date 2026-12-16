package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface UserRepository {
    record AdminUserSummary(
            UserId id,
            String name,
            UserRole role,
            Instant createdAt,
            int seenCount,
            int ownedWatchlistCount
    ) {
    }

    Map<UserId, String> findNamesByIds(Set<UserId> ids);

    List<AdminUserSummary> findAllAdminSummaries();

    long countByRole(UserRole role);

    Optional<User> findById(UserId id);

    Optional<User> findByName(String name);

    Optional<User> findByNameIgnoreCase(String name);

    Optional<User> findByFriendCode(FriendCode friendCode);

    Optional<Integer> findTokenVersionById(UserId id);

    User save(User user);

    void updateFriendCode(UserId userId, FriendCode friendCode);

    void updateRole(UserId userId, UserRole role);

    void addSeenMedia(UserId userId, MediaId mediaId, Instant seenAt);

    void removeSeenMedia(UserId userId, MediaId mediaId);

    void addInProgressMedia(UserId userId, MediaId mediaId, Instant updatedAt);

    void removeInProgressMedia(UserId userId, MediaId mediaId);

    Optional<ProgressStatus> findMediaProgress(UserId userId, MediaId mediaId);

    void updateLastGenerated(UserId userId, MediaId mediaId, Instant generatedAt);

    void updateQueryFlavor(UserId userId, QueryFlavor flavor);

    int updatePasswordHashAndIncrementTokenVersion(UserId userId, String passwordHash);

    void incrementTokenVersion(UserId userId);

    void deleteById(UserId id);
}
