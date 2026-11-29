package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface UserRepository {
    Map<UserId, String> findNamesByIds(Set<UserId> ids);

    Optional<User> findById(UserId id);

    Optional<User> findByName(String name);

    Optional<Integer> findTokenVersionById(UserId id);

    User save(User user);

    void addSeenMedia(UserId userId, ImdbId imdbId, Instant seenAt);

    void removeSeenMedia(UserId userId, ImdbId imdbId);

    void updateLastGenerated(UserId userId, ImdbId imdbId, Instant generatedAt);

    void updateQueryFlavor(UserId userId, QueryFlavor flavor);

    int updatePasswordHashAndIncrementTokenVersion(UserId userId, String passwordHash);

    void incrementTokenVersion(UserId userId);

    void deleteById(UserId id);
}
