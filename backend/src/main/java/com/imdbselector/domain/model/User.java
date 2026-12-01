package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class User {
    private final UserId id;
    private final String name;
    private String passwordHash;
    private final Set<MediaId> seenMediaIds;
    private MediaId lastGeneratedMediaId;
    private Instant lastGeneratedAt;
    private final Instant createdAt;
    private QueryFlavor queryFlavor;
    private int tokenVersion;
    private UserRole role;

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt
    ) {
        this(id, name, passwordHash, seenMediaIds, lastGeneratedMediaId, lastGeneratedAt, createdAt, QueryFlavor.NETFLIX_AND_CHILL, 0);
    }

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt,
            QueryFlavor queryFlavor
    ) {
        this(id, name, passwordHash, seenMediaIds, lastGeneratedMediaId, lastGeneratedAt, createdAt, queryFlavor, 0);
    }

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt,
            QueryFlavor queryFlavor,
            int tokenVersion
    ) {
        this(id, name, passwordHash, seenMediaIds, lastGeneratedMediaId, lastGeneratedAt, createdAt, queryFlavor, tokenVersion, UserRole.USER);
    }

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt,
            QueryFlavor queryFlavor,
            int tokenVersion,
            UserRole role
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Username must not be blank");
        }
        if (tokenVersion < 0) {
            throw new IllegalArgumentException("tokenVersion must not be negative");
        }
        this.name = name.trim();
        this.passwordHash = passwordHash;
        this.seenMediaIds = seenMediaIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(seenMediaIds);
        this.lastGeneratedMediaId = lastGeneratedMediaId;
        this.lastGeneratedAt = lastGeneratedAt;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.queryFlavor = queryFlavor == null ? QueryFlavor.NETFLIX_AND_CHILL : queryFlavor;
        this.tokenVersion = tokenVersion;
        this.role = role == null ? UserRole.USER : role;
    }

    public static User create(String name) {
        return new User(UserId.random(), name, null, Set.of(), null, null, Instant.now(), QueryFlavor.NETFLIX_AND_CHILL, 0);
    }

    public static User register(String name, String passwordHash) {
        return register(name, passwordHash, Instant.now());
    }

    public static User register(String name, String passwordHash, Instant createdAt) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        return new User(UserId.random(), name, passwordHash, Set.of(), null, null, createdAt, QueryFlavor.NETFLIX_AND_CHILL, 0);
    }

    public void markAsSeen(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        seenMediaIds.add(mediaId);
    }

    public void unmarkAsSeen(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        seenMediaIds.remove(mediaId);
    }

    public void recordGenerated(MediaId mediaId, Instant generatedAt) {
        this.lastGeneratedMediaId = Objects.requireNonNull(mediaId, "mediaId must not be null");
        this.lastGeneratedAt = Objects.requireNonNull(generatedAt, "generatedAt must not be null");
    }

    public void changePasswordHash(String newPasswordHash) {
        if (newPasswordHash == null || newPasswordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        this.passwordHash = newPasswordHash;
    }

    public void changeQueryFlavor(QueryFlavor queryFlavor) {
        this.queryFlavor = Objects.requireNonNull(queryFlavor, "queryFlavor must not be null");
    }

    public void incrementTokenVersion() {
        this.tokenVersion++;
    }

    public void changeRole(UserRole role) {
        this.role = Objects.requireNonNull(role, "role must not be null");
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public boolean hasSeen(MediaId mediaId) {
        return seenMediaIds.contains(mediaId);
    }

    public boolean isLastGeneratedUnseen() {
        return lastGeneratedMediaId != null && !seenMediaIds.contains(lastGeneratedMediaId);
    }

    public UserId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Set<MediaId> seenMediaIds() {
        return Collections.unmodifiableSet(seenMediaIds);
    }

    public MediaId lastGeneratedMediaId() {
        return lastGeneratedMediaId;
    }

    public Instant lastGeneratedAt() {
        return lastGeneratedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public QueryFlavor queryFlavor() {
        return queryFlavor;
    }

    public int tokenVersion() {
        return tokenVersion;
    }

    public UserRole role() {
        return role;
    }
}
