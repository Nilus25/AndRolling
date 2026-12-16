package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FriendshipRepository {
    Optional<Friendship> findBetween(UserId first, UserId second);

    boolean areFriends(UserId first, UserId second);

    List<Friendship> findAllForUser(UserId userId);

    Set<UserId> findAcceptedFriendIds(UserId userId);

    long countAcceptedForUser(UserId userId);

    long countPendingOutgoingForUser(UserId userId);

    Friendship save(Friendship friendship);

    boolean deleteBetween(UserId first, UserId second);

    void deleteAllForUser(UserId userId);
}
