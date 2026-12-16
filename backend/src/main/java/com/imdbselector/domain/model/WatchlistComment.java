package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Objects;

public final class WatchlistComment {
    private final WatchlistCommentId id;
    private final WatchlistId watchlistId;
    private final UserId authorUserId;
    private RoomCommentBody body;
    private final Instant createdAt;
    private Instant updatedAt;

    public WatchlistComment(
            WatchlistCommentId id,
            WatchlistId watchlistId,
            UserId authorUserId,
            RoomCommentBody body,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.watchlistId = Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        this.authorUserId = Objects.requireNonNull(authorUserId, "authorUserId must not be null");
        this.body = Objects.requireNonNull(body, "body must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public static WatchlistComment create(
            WatchlistId watchlistId,
            UserId authorUserId,
            RoomCommentBody body,
            Instant now
    ) {
        Instant timestamp = Objects.requireNonNull(now, "now must not be null");
        return new WatchlistComment(
                WatchlistCommentId.random(),
                watchlistId,
                authorUserId,
                body,
                timestamp,
                timestamp
        );
    }

    public boolean isAuthoredBy(UserId userId) {
        return userId != null && authorUserId.equals(userId);
    }

    public boolean isEdited() {
        return updatedAt.isAfter(createdAt);
    }

    public void edit(RoomCommentBody nextBody, Instant editedAt) {
        this.body = Objects.requireNonNull(nextBody, "nextBody must not be null");
        this.updatedAt = Objects.requireNonNull(editedAt, "editedAt must not be null");
    }

    public WatchlistCommentId id() {
        return id;
    }

    public WatchlistId watchlistId() {
        return watchlistId;
    }

    public UserId authorUserId() {
        return authorUserId;
    }

    public RoomCommentBody body() {
        return body;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
