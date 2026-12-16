package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.UserSubscription;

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
    private final Set<MediaId> inProgressMediaIds;
    private MediaId lastGeneratedMediaId;
    private Instant lastGeneratedAt;
    private final Instant createdAt;
    private QueryFlavor queryFlavor;
    private int tokenVersion;
    private UserRole role;
    private RegionCode watchRegion;
    private final Set<UserSubscription> subscriptions;
    private FriendCode friendCode;

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            Set<MediaId> inProgressMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt,
            QueryFlavor queryFlavor,
            int tokenVersion,
            UserRole role,
            RegionCode watchRegion,
            Set<UserSubscription> subscriptions
    ) {
        this(
                id,
                name,
                passwordHash,
                seenMediaIds,
                inProgressMediaIds,
                lastGeneratedMediaId,
                lastGeneratedAt,
                createdAt,
                queryFlavor,
                tokenVersion,
                role,
                watchRegion,
                subscriptions,
                null
        );
    }

    public User(
            UserId id,
            String name,
            String passwordHash,
            Set<MediaId> seenMediaIds,
            Set<MediaId> inProgressMediaIds,
            MediaId lastGeneratedMediaId,
            Instant lastGeneratedAt,
            Instant createdAt,
            QueryFlavor queryFlavor,
            int tokenVersion,
            UserRole role,
            RegionCode watchRegion,
            Set<UserSubscription> subscriptions,
            FriendCode friendCode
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
        this.inProgressMediaIds = inProgressMediaIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(inProgressMediaIds);
        this.inProgressMediaIds.removeAll(this.seenMediaIds);
        this.lastGeneratedMediaId = lastGeneratedMediaId;
        this.lastGeneratedAt = lastGeneratedAt;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.queryFlavor = queryFlavor == null ? QueryFlavor.NETFLIX_AND_CHILL : queryFlavor;
        this.tokenVersion = tokenVersion;
        this.role = role == null ? UserRole.USER : role;
        this.watchRegion = watchRegion;
        this.subscriptions = subscriptions == null
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(subscriptions);
        this.friendCode = friendCode;
    }

    public static Builder builder(UserId id, String name) {
        return new Builder(id, name);
    }

    public static User create(String name) {
        return builder(UserId.random(), name).build();
    }

    public static User register(String name, String passwordHash) {
        return register(name, passwordHash, Instant.now());
    }

    public static User register(String name, String passwordHash, Instant createdAt) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        return builder(UserId.random(), name)
                .passwordHash(passwordHash)
                .createdAt(createdAt)
                .build();
    }

    public void markAsSeen(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        inProgressMediaIds.remove(mediaId);
        seenMediaIds.add(mediaId);
    }

    public void unmarkAsSeen(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        seenMediaIds.remove(mediaId);
    }

    public void startProgress(MediaItem mediaItem) {
        Objects.requireNonNull(mediaItem, "mediaItem must not be null");
        if (mediaItem.mediaType() == null || !mediaItem.mediaType().isEpisodic()) {
            throw new UnprocessableEntityException("Only episodic media types can be marked as in progress");
        }
        if (seenMediaIds.contains(mediaItem.id())) {
            throw new DuplicateResourceException("Media item is already marked as seen: " + mediaItem.id().value());
        }
        inProgressMediaIds.add(mediaItem.id());
    }

    public void clearProgress(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        inProgressMediaIds.remove(mediaId);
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

    public void changeWatchRegion(RegionCode watchRegion) {
        this.watchRegion = watchRegion;
    }

    public void changeFriendCode(FriendCode friendCode) {
        this.friendCode = friendCode;
    }

    public void replaceSubscriptions(Set<UserSubscription> nextSubscriptions) {
        this.subscriptions.clear();
        if (nextSubscriptions != null) {
            for (UserSubscription subscription : nextSubscriptions) {
                if (subscription != null) {
                    this.subscriptions.add(subscription);
                }
            }
        }
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public boolean hasSeen(MediaId mediaId) {
        return seenMediaIds.contains(mediaId);
    }

    public boolean isInProgress(MediaId mediaId) {
        return inProgressMediaIds.contains(mediaId);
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

    public Set<MediaId> inProgressMediaIds() {
        return Collections.unmodifiableSet(inProgressMediaIds);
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

    public RegionCode watchRegion() {
        return watchRegion;
    }

    public Set<UserSubscription> subscriptions() {
        return Collections.unmodifiableSet(subscriptions);
    }

    public FriendCode friendCode() {
        return friendCode;
    }

    public static final class Builder {
        private final UserId id;
        private final String name;
        private String passwordHash;
        private Set<MediaId> seenMediaIds = Set.of();
        private Set<MediaId> inProgressMediaIds = Set.of();
        private MediaId lastGeneratedMediaId;
        private Instant lastGeneratedAt;
        private Instant createdAt;
        private QueryFlavor queryFlavor = QueryFlavor.NETFLIX_AND_CHILL;
        private int tokenVersion;
        private UserRole role = UserRole.USER;
        private RegionCode watchRegion;
        private Set<UserSubscription> subscriptions = Set.of();
        private FriendCode friendCode;

        private Builder(UserId id, String name) {
            this.id = id;
            this.name = name;
        }

        public Builder passwordHash(String passwordHash) { this.passwordHash = passwordHash; return this; }
        public Builder seenMediaIds(Set<MediaId> seenMediaIds) { this.seenMediaIds = seenMediaIds; return this; }
        public Builder inProgressMediaIds(Set<MediaId> inProgressMediaIds) { this.inProgressMediaIds = inProgressMediaIds; return this; }
        public Builder lastGeneratedMediaId(MediaId lastGeneratedMediaId) { this.lastGeneratedMediaId = lastGeneratedMediaId; return this; }
        public Builder lastGeneratedAt(Instant lastGeneratedAt) { this.lastGeneratedAt = lastGeneratedAt; return this; }
        public Builder createdAt(Instant createdAt) { this.createdAt = createdAt; return this; }
        public Builder queryFlavor(QueryFlavor queryFlavor) { this.queryFlavor = queryFlavor; return this; }
        public Builder tokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; return this; }
        public Builder role(UserRole role) { this.role = role; return this; }
        public Builder watchRegion(RegionCode watchRegion) { this.watchRegion = watchRegion; return this; }
        public Builder subscriptions(Set<UserSubscription> subscriptions) { this.subscriptions = subscriptions; return this; }
        public Builder friendCode(FriendCode friendCode) { this.friendCode = friendCode; return this; }

        public User build() {
            return new User(
                    id, name, passwordHash, seenMediaIds, inProgressMediaIds,
                    lastGeneratedMediaId, lastGeneratedAt, createdAt, queryFlavor,
                    tokenVersion, role, watchRegion, subscriptions, friendCode
            );
        }
    }
}
