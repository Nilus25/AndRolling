package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.valueobject.FriendshipStatus;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.Objects;

public final class Friendship {
    private final UserId userLowId;
    private final UserId userHighId;
    private final UserId requesterId;
    private FriendshipStatus status;
    private final Instant createdAt;
    private Instant respondedAt;

    public Friendship(
            UserId userLowId,
            UserId userHighId,
            UserId requesterId,
            FriendshipStatus status,
            Instant createdAt,
            Instant respondedAt
    ) {
        Objects.requireNonNull(userLowId, "userLowId must not be null");
        Objects.requireNonNull(userHighId, "userHighId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        if (userLowId.equals(userHighId)) {
            throw new IllegalArgumentException("Users in a friendship must be distinct");
        }
        if (compareUsers(userLowId, userHighId) >= 0) {
            throw new IllegalArgumentException("userLowId must be strictly less than userHighId");
        }
        if (!requesterId.equals(userLowId) && !requesterId.equals(userHighId)) {
            throw new IllegalArgumentException("requesterId must be one of the friendship participants");
        }
        this.userLowId = userLowId;
        this.userHighId = userHighId;
        this.requesterId = requesterId;
        this.status = status;
        this.createdAt = createdAt;
        this.respondedAt = respondedAt;
    }

    public static Friendship request(UserId requesterId, UserId targetUserId, Instant createdAt) {
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");
        if (requesterId.equals(targetUserId)) {
            throw new IllegalArgumentException("You cannot send a friend request to yourself");
        }
        UserId low = lowOf(requesterId, targetUserId);
        UserId high = highOf(requesterId, targetUserId);
        return new Friendship(low, high, requesterId, FriendshipStatus.PENDING, createdAt, null);
    }

    public static UserId lowOf(UserId first, UserId second) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        return compareUsers(first, second) <= 0 ? first : second;
    }

    public static UserId highOf(UserId first, UserId second) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        return compareUsers(first, second) <= 0 ? second : first;
    }

    private static int compareUsers(UserId first, UserId second) {
        return first.value().toString().compareTo(second.value().toString());
    }

    public void accept(UserId actorId, Instant now) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (!involves(actorId)) {
            throw new ForbiddenException("You are not part of this friend request");
        }
        if (requesterId.equals(actorId)) {
            throw new ForbiddenException("You cannot accept your own friend request");
        }
        if (status == FriendshipStatus.ACCEPTED) {
            return;
        }
        this.status = FriendshipStatus.ACCEPTED;
        this.respondedAt = now;
    }

    public boolean involves(UserId userId) {
        return userId != null && (userLowId.equals(userId) || userHighId.equals(userId));
    }

    public UserId otherUser(UserId userId) {
        if (userLowId.equals(userId)) {
            return userHighId;
        }
        if (userHighId.equals(userId)) {
            return userLowId;
        }
        throw new IllegalArgumentException("User is not part of this friendship");
    }

    public boolean isAccepted() {
        return status == FriendshipStatus.ACCEPTED;
    }

    public boolean isPending() {
        return status == FriendshipStatus.PENDING;
    }

    public boolean isOutgoingFrom(UserId userId) {
        return isPending() && requesterId.equals(userId);
    }

    public boolean isIncomingFor(UserId userId) {
        return isPending() && involves(userId) && !requesterId.equals(userId);
    }

    public UserId userLowId() {
        return userLowId;
    }

    public UserId userHighId() {
        return userHighId;
    }

    public UserId requesterId() {
        return requesterId;
    }

    public FriendshipStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant respondedAt() {
        return respondedAt;
    }
}
