package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Instant;
import java.util.Objects;

public final class WatchlistSuggestion {
    private final WatchlistSuggestionId id;
    private final WatchlistId watchlistId;
    private final MediaId mediaId;
    private final UserId authorUserId;
    private final SuggestionNote note;
    private SuggestionStatus status;
    private int voteCount;
    private UserId resolvedByUserId;
    private Instant resolvedAt;
    private final Instant createdAt;

    public WatchlistSuggestion(
            WatchlistSuggestionId id,
            WatchlistId watchlistId,
            MediaId mediaId,
            UserId authorUserId,
            SuggestionNote note,
            SuggestionStatus status,
            int voteCount,
            UserId resolvedByUserId,
            Instant resolvedAt,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.watchlistId = Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        this.mediaId = Objects.requireNonNull(mediaId, "mediaId must not be null");
        this.authorUserId = Objects.requireNonNull(authorUserId, "authorUserId must not be null");
        this.note = note;
        this.status = Objects.requireNonNull(status, "status must not be null");
        if (voteCount < 0) {
            throw new IllegalArgumentException("voteCount must not be negative");
        }
        this.voteCount = voteCount;
        this.resolvedByUserId = resolvedByUserId;
        this.resolvedAt = resolvedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static WatchlistSuggestion propose(
            WatchlistId watchlistId,
            MediaId mediaId,
            UserId authorUserId,
            SuggestionNote note,
            Instant createdAt
    ) {
        return new WatchlistSuggestion(
                WatchlistSuggestionId.random(),
                watchlistId,
                mediaId,
                authorUserId,
                note,
                SuggestionStatus.PENDING,
                0,
                null,
                null,
                createdAt
        );
    }

    public boolean isPending() {
        return status == SuggestionStatus.PENDING;
    }

    public boolean isAuthoredBy(UserId userId) {
        return userId != null && authorUserId.equals(userId);
    }

    public void accept(UserId resolverId, Instant resolvedAt) {
        Objects.requireNonNull(resolverId, "resolverId must not be null");
        Instant now = Objects.requireNonNull(resolvedAt, "resolvedAt must not be null");
        if (status != SuggestionStatus.PENDING) {
            throw new IllegalStateException("Only pending suggestions can be accepted");
        }
        this.status = SuggestionStatus.ACCEPTED;
        this.resolvedByUserId = resolverId;
        this.resolvedAt = now;
    }

    public void dismiss(UserId resolverId, Instant resolvedAt) {
        Objects.requireNonNull(resolverId, "resolverId must not be null");
        Instant now = Objects.requireNonNull(resolvedAt, "resolvedAt must not be null");
        if (status != SuggestionStatus.PENDING) {
            throw new IllegalStateException("Only pending suggestions can be dismissed");
        }
        this.status = SuggestionStatus.DISMISSED;
        this.resolvedByUserId = resolverId;
        this.resolvedAt = now;
    }

    public void reopen() {
        if (status == SuggestionStatus.PENDING) {
            return;
        }
        this.status = SuggestionStatus.PENDING;
        this.resolvedByUserId = null;
        this.resolvedAt = null;
    }

    public WatchlistSuggestion withVoteCount(int nextVoteCount) {
        return new WatchlistSuggestion(
                id,
                watchlistId,
                mediaId,
                authorUserId,
                note,
                status,
                nextVoteCount,
                resolvedByUserId,
                resolvedAt,
                createdAt
        );
    }

    public WatchlistSuggestionId id() {
        return id;
    }

    public WatchlistId watchlistId() {
        return watchlistId;
    }

    public MediaId mediaId() {
        return mediaId;
    }

    public UserId authorUserId() {
        return authorUserId;
    }

    public SuggestionNote note() {
        return note;
    }

    public SuggestionStatus status() {
        return status;
    }

    public int voteCount() {
        return voteCount;
    }

    public UserId resolvedByUserId() {
        return resolvedByUserId;
    }

    public Instant resolvedAt() {
        return resolvedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
