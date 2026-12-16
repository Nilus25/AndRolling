package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.LegacyMigrationUserReader;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.infrastructure.jooq.tables.records.UsersRecord;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Query;
import org.jooq.Result;
import org.jooq.impl.DSL;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
import static com.imdbselector.infrastructure.jooq.Tables.USER_STREAMING_SUBSCRIPTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;

public final class JooqUserRepository implements UserRepository, LegacyMigrationUserReader {
    private static final int BATCH_SIZE = 500;

    private final DSLContext dsl;
    private final Clock clock;

    public JooqUserRepository(DSLContext dsl) {
        this(dsl, Clock.systemUTC());
    }

    public JooqUserRepository(DSLContext dsl, Clock clock) {
        this.dsl = Objects.requireNonNull(dsl);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public List<User> findAll() {
        Result<UsersRecord> rows = dsl.selectFrom(USERS).orderBy(USERS.NAME.asc()).fetch();
        Map<UUID, Set<MediaId>> seenByUser = new java.util.HashMap<>();
        Map<UUID, Set<MediaId>> inProgressByUser = new java.util.HashMap<>();
        dsl.select(USER_SEEN_MEDIA.USER_ID, USER_SEEN_MEDIA.MEDIA_ID, USER_SEEN_MEDIA.STATUS)
                .from(USER_SEEN_MEDIA)
                .fetch()
                .forEach(r -> {
                    UUID uid = r.get(USER_SEEN_MEDIA.USER_ID);
                    MediaId mid = new MediaId(r.get(USER_SEEN_MEDIA.MEDIA_ID));
                    String status = r.get(USER_SEEN_MEDIA.STATUS);
                    if (ProgressStatus.IN_PROGRESS.name().equals(status)) {
                        inProgressByUser.computeIfAbsent(uid, k -> new LinkedHashSet<>()).add(mid);
                    } else {
                        seenByUser.computeIfAbsent(uid, k -> new LinkedHashSet<>()).add(mid);
                    }
                });

        Map<UUID, Set<UserSubscription>> subscriptionsByUser = new java.util.HashMap<>();
        dsl.select(
                        USER_STREAMING_SUBSCRIPTIONS.USER_ID,
                        USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID,
                        USER_STREAMING_SUBSCRIPTIONS.REGION_CODE
                )
                .from(USER_STREAMING_SUBSCRIPTIONS)
                .fetch()
                .forEach(r -> {
                    Integer providerId = r.get(USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID);
                    String regionCode = r.get(USER_STREAMING_SUBSCRIPTIONS.REGION_CODE);
                    if (providerId != null && providerId > 0 && regionCode != null && !regionCode.isBlank()) {
                        subscriptionsByUser
                                .computeIfAbsent(r.get(USER_STREAMING_SUBSCRIPTIONS.USER_ID), k -> new LinkedHashSet<>())
                                .add(UserSubscription.of(providerId, regionCode));
                    }
                });

        return rows.map(r -> mapUser(
                r,
                seenByUser.getOrDefault(r.getId(), Set.of()),
                inProgressByUser.getOrDefault(r.getId(), Set.of()),
                subscriptionsByUser.getOrDefault(r.getId(), Set.of())
        ));
    }

    @Override
    public Map<UserId, String> findNamesByIds(Set<UserId> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Set<UUID> uuids = ids.stream().map(UserId::value).collect(Collectors.toSet());
        return dsl.select(USERS.ID, USERS.NAME)
                .from(USERS)
                .where(USERS.ID.in(uuids))
                .fetchMap(r -> new UserId(r.get(USERS.ID)), r -> r.get(USERS.NAME));
    }

    @Override
    public List<AdminUserSummary> findAllAdminSummaries() {
        Field<Integer> seenCountField = DSL.countDistinct(
                DSL.when(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name()), USER_SEEN_MEDIA.MEDIA_ID)
        ).as("seen_count");
        Field<Integer> watchlistCountField = DSL.countDistinct(WATCHLISTS.ID).as("watchlist_count");
        return dsl.select(
                        USERS.ID,
                        USERS.NAME,
                        USERS.ROLE,
                        USERS.CREATED_AT,
                        seenCountField,
                        watchlistCountField
                )
                .from(USERS)
                .leftJoin(USER_SEEN_MEDIA).on(USER_SEEN_MEDIA.USER_ID.eq(USERS.ID))
                .leftJoin(WATCHLISTS).on(WATCHLISTS.OWNER_USER_ID.eq(USERS.ID))
                .groupBy(USERS.ID, USERS.NAME, USERS.ROLE, USERS.CREATED_AT)
                .orderBy(USERS.CREATED_AT.asc(), USERS.NAME.asc())
                .fetch(r -> new AdminUserSummary(
                        new UserId(r.get(USERS.ID)),
                        r.get(USERS.NAME),
                        UserRole.fromString(r.get(USERS.ROLE)),
                        r.get(USERS.CREATED_AT).toInstant(),
                        r.get(seenCountField),
                        r.get(watchlistCountField)
                ));
    }

    @Override
    public long countByRole(UserRole role) {
        Integer count = dsl.selectCount()
                .from(USERS)
                .where(USERS.ROLE.eq(role.name()))
                .fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }

    @Override
    public void updateRole(UserId userId, UserRole role) {
        dsl.update(USERS)
                .set(USERS.ROLE, role.name())
                .where(USERS.ID.eq(userId.value()))
                .execute();
    }

    @Override
    public Optional<User> findById(UserId id) {
        return findOne(dsl.selectFrom(USERS).where(USERS.ID.eq(id.value())).fetchOne());
    }

    @Override
    public Optional<User> findByName(String name) {
        return findOne(dsl.selectFrom(USERS).where(USERS.NAME.eq(name)).fetchOne());
    }

    @Override
    public Optional<User> findByNameIgnoreCase(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return findOne(dsl.selectFrom(USERS)
                .where(DSL.lower(USERS.NAME).eq(name.trim().toLowerCase(java.util.Locale.ROOT)))
                .fetchOne());
    }

    @Override
    public Optional<User> findByFriendCode(FriendCode friendCode) {
        if (friendCode == null) {
            return Optional.empty();
        }
        return findOne(dsl.selectFrom(USERS)
                .where(USERS.FRIEND_CODE.eq(friendCode.value()))
                .fetchOne());
    }

    @Override
    public void updateFriendCode(UserId userId, FriendCode friendCode) {
        dsl.update(USERS)
                .set(USERS.FRIEND_CODE, friendCode == null ? null : friendCode.value())
                .where(USERS.ID.eq(userId.value()))
                .execute();
    }

    @Override
    public Optional<Integer> findTokenVersionById(UserId id) {
        Integer version = dsl.select(USERS.TOKEN_VERSION)
                .from(USERS)
                .where(USERS.ID.eq(id.value()))
                .fetchOne(USERS.TOKEN_VERSION);
        return Optional.ofNullable(version);
    }

    private Optional<User> findOne(UsersRecord record) {
        if (record == null) {
            return Optional.empty();
        }
        Set<MediaId> seen = new LinkedHashSet<>();
        Set<MediaId> inProgress = new LinkedHashSet<>();
        dsl.select(USER_SEEN_MEDIA.MEDIA_ID, USER_SEEN_MEDIA.STATUS)
                .from(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(record.getId()))
                .orderBy(USER_SEEN_MEDIA.SEEN_AT.desc(), USER_SEEN_MEDIA.MEDIA_ID.asc())
                .fetch()
                .forEach(r -> {
                    MediaId mediaId = new MediaId(r.value1());
                    if (ProgressStatus.IN_PROGRESS.name().equals(r.value2())) {
                        inProgress.add(mediaId);
                    } else {
                        seen.add(mediaId);
                    }
                });

        Set<UserSubscription> subscriptions = new LinkedHashSet<>();
        dsl.select(
                        USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID,
                        USER_STREAMING_SUBSCRIPTIONS.REGION_CODE
                )
                .from(USER_STREAMING_SUBSCRIPTIONS)
                .where(USER_STREAMING_SUBSCRIPTIONS.USER_ID.eq(record.getId()))
                .orderBy(
                        USER_STREAMING_SUBSCRIPTIONS.REGION_CODE.asc(),
                        USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID.asc()
                )
                .fetch()
                .forEach(row -> {
                    Integer providerId = row.get(USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID);
                    String regionCode = row.get(USER_STREAMING_SUBSCRIPTIONS.REGION_CODE);
                    if (providerId != null && providerId > 0 && regionCode != null && !regionCode.isBlank()) {
                        subscriptions.add(UserSubscription.of(providerId, regionCode));
                    }
                });

        return Optional.of(mapUser(record, seen, inProgress, subscriptions));
    }

    private User mapUser(
            UsersRecord record,
            Set<MediaId> seen,
            Set<MediaId> inProgress,
            Set<UserSubscription> subscriptions
    ) {
        UUID lastId = record.getLastGeneratedMediaId();
        OffsetDateTime lastAt = record.getLastGeneratedAt();
        Integer rawVersion = record.getTokenVersion();
        String rawWatchRegion = record.getWatchRegion();
        String rawFriendCode = record.getFriendCode();
        return new User(
                new UserId(record.getId()),
                record.getName(),
                record.getPasswordHash(),
                seen,
                inProgress,
                lastId == null ? null : new MediaId(lastId),
                lastAt == null ? null : lastAt.toInstant(),
                record.getCreatedAt().toInstant(),
                QueryFlavor.fromString(record.getQueryFlavor()),
                rawVersion == null ? 0 : rawVersion,
                UserRole.fromString(record.getRole()),
                rawWatchRegion == null || rawWatchRegion.isBlank() ? null : RegionCode.of(rawWatchRegion),
                subscriptions,
                rawFriendCode == null || rawFriendCode.isBlank() ? null : FriendCode.of(rawFriendCode)
        );
    }

    @Override
    public User save(User user) {
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
            OffsetDateTime created = user.createdAt().atOffset(ZoneOffset.UTC);
            OffsetDateTime lastGenAt = user.lastGeneratedAt() == null ? null : user.lastGeneratedAt().atOffset(ZoneOffset.UTC);
            UUID lastGenId = user.lastGeneratedMediaId() == null ? null : user.lastGeneratedMediaId().value();

            tx.insertInto(USERS)
                    .set(USERS.ID, user.id().value())
                    .set(USERS.NAME, user.name())
                    .set(USERS.PASSWORD_HASH, user.passwordHash())
                    .set(USERS.LAST_GENERATED_MEDIA_ID, lastGenId)
                    .set(USERS.LAST_GENERATED_AT, lastGenAt)
                    .set(USERS.CREATED_AT, created)
                    .set(USERS.QUERY_FLAVOR, user.queryFlavor().name())
                    .set(USERS.TOKEN_VERSION, user.tokenVersion())
                    .set(USERS.ROLE, user.role().name())
                    .set(USERS.WATCH_REGION, user.watchRegion() == null ? null : user.watchRegion().value())
                    .set(USERS.FRIEND_CODE, user.friendCode() == null ? null : user.friendCode().value())
                    .onConflict(USERS.ID)
                    .doUpdate()
                    .set(USERS.NAME, user.name())
                    .set(USERS.PASSWORD_HASH, user.passwordHash())
                    .set(USERS.LAST_GENERATED_MEDIA_ID, lastGenId)
                    .set(USERS.LAST_GENERATED_AT, lastGenAt)
                    .set(USERS.QUERY_FLAVOR, user.queryFlavor().name())
                    .set(USERS.TOKEN_VERSION, user.tokenVersion())
                    .set(USERS.ROLE, user.role().name())
                    .set(USERS.WATCH_REGION, user.watchRegion() == null ? null : user.watchRegion().value())
                    .set(USERS.FRIEND_CODE, user.friendCode() == null ? null : user.friendCode().value())
                    .execute();

            Set<UUID> allTrackedRawIds = new java.util.HashSet<>();
            user.seenMediaIds().stream().map(MediaId::value).forEach(allTrackedRawIds::add);
            user.inProgressMediaIds().stream().map(MediaId::value).forEach(allTrackedRawIds::add);

            if (allTrackedRawIds.isEmpty()) {
                tx.deleteFrom(USER_SEEN_MEDIA)
                        .where(USER_SEEN_MEDIA.USER_ID.eq(user.id().value()))
                        .execute();
            } else {
                tx.deleteFrom(USER_SEEN_MEDIA)
                        .where(USER_SEEN_MEDIA.USER_ID.eq(user.id().value())
                                .and(USER_SEEN_MEDIA.MEDIA_ID.notIn(allTrackedRawIds)))
                        .execute();
            }

            List<Query> insertQueries = new ArrayList<>(allTrackedRawIds.size());
            for (MediaId mediaId : user.seenMediaIds()) {
                insertQueries.add(
                        tx.insertInto(USER_SEEN_MEDIA)
                                .set(USER_SEEN_MEDIA.USER_ID, user.id().value())
                                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                                .set(USER_SEEN_MEDIA.SEEN_AT, now)
                                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.SEEN.name())
                                .onConflict(USER_SEEN_MEDIA.USER_ID, USER_SEEN_MEDIA.MEDIA_ID)
                                .doUpdate()
                                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.SEEN.name())
                );
            }
            for (MediaId mediaId : user.inProgressMediaIds()) {
                insertQueries.add(
                        tx.insertInto(USER_SEEN_MEDIA)
                                .set(USER_SEEN_MEDIA.USER_ID, user.id().value())
                                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                                .set(USER_SEEN_MEDIA.SEEN_AT, now)
                                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.IN_PROGRESS.name())
                                .onConflict(USER_SEEN_MEDIA.USER_ID, USER_SEEN_MEDIA.MEDIA_ID)
                                .doUpdate()
                                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.IN_PROGRESS.name())
                );
            }
            for (int start = 0; start < insertQueries.size(); start += BATCH_SIZE) {
                int end = Math.min(start + BATCH_SIZE, insertQueries.size());
                tx.batch(insertQueries.subList(start, end)).execute();
            }

            Set<UserSubscription> subscriptions = user.subscriptions();
            tx.deleteFrom(USER_STREAMING_SUBSCRIPTIONS)
                    .where(USER_STREAMING_SUBSCRIPTIONS.USER_ID.eq(user.id().value()))
                    .execute();
            if (!subscriptions.isEmpty()) {
                List<Query> subInserts = new ArrayList<>(subscriptions.size());
                for (UserSubscription subscription : subscriptions) {
                    subInserts.add(
                            tx.insertInto(USER_STREAMING_SUBSCRIPTIONS)
                                    .set(USER_STREAMING_SUBSCRIPTIONS.USER_ID, user.id().value())
                                    .set(USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID, subscription.providerId())
                                    .set(USER_STREAMING_SUBSCRIPTIONS.REGION_CODE, subscription.regionCode().value())
                                    .set(USER_STREAMING_SUBSCRIPTIONS.CREATED_AT, now)
                                    .onConflict(
                                            USER_STREAMING_SUBSCRIPTIONS.USER_ID,
                                            USER_STREAMING_SUBSCRIPTIONS.TMDB_PROVIDER_ID,
                                            USER_STREAMING_SUBSCRIPTIONS.REGION_CODE
                                    )
                                    .doNothing()
                    );
                }
                tx.batch(subInserts).execute();
            }
        });
        return user;
    }

    @Override
    public void addSeenMedia(UserId userId, MediaId mediaId, Instant seenAt) {
        OffsetDateTime seenAtOffset = seenAt.atOffset(ZoneOffset.UTC);
        dsl.insertInto(USER_SEEN_MEDIA)
                .set(USER_SEEN_MEDIA.USER_ID, userId.value())
                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                .set(USER_SEEN_MEDIA.SEEN_AT, seenAtOffset)
                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.SEEN.name())
                .onConflict(USER_SEEN_MEDIA.USER_ID, USER_SEEN_MEDIA.MEDIA_ID)
                .doUpdate()
                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.SEEN.name())
                .set(USER_SEEN_MEDIA.SEEN_AT, seenAtOffset)
                .execute();
    }

    @Override
    public void removeSeenMedia(UserId userId, MediaId mediaId) {
        dsl.deleteFrom(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                        .and(USER_SEEN_MEDIA.MEDIA_ID.eq(mediaId.value()))
                        .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name())))
                .execute();
    }

    @Override
    public void addInProgressMedia(UserId userId, MediaId mediaId, Instant updatedAt) {
        dsl.insertInto(USER_SEEN_MEDIA)
                .set(USER_SEEN_MEDIA.USER_ID, userId.value())
                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                .set(USER_SEEN_MEDIA.SEEN_AT, updatedAt.atOffset(ZoneOffset.UTC))
                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.IN_PROGRESS.name())
                .onConflict(USER_SEEN_MEDIA.USER_ID, USER_SEEN_MEDIA.MEDIA_ID)
                .doNothing()
                .execute();
    }

    @Override
    public void removeInProgressMedia(UserId userId, MediaId mediaId) {
        dsl.deleteFrom(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                        .and(USER_SEEN_MEDIA.MEDIA_ID.eq(mediaId.value()))
                        .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.IN_PROGRESS.name())))
                .execute();
    }

    @Override
    public Optional<ProgressStatus> findMediaProgress(UserId userId, MediaId mediaId) {
        String status = dsl.select(USER_SEEN_MEDIA.STATUS)
                .from(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                        .and(USER_SEEN_MEDIA.MEDIA_ID.eq(mediaId.value())))
                .fetchOne(USER_SEEN_MEDIA.STATUS);
        if (status == null) {
            return Optional.empty();
        }
        return Optional.of(ProgressStatus.IN_PROGRESS.name().equals(status)
                ? ProgressStatus.IN_PROGRESS
                : ProgressStatus.SEEN);
    }

    @Override
    public void updateLastGenerated(UserId userId, MediaId mediaId, Instant generatedAt) {
        dsl.update(USERS)
                .set(USERS.LAST_GENERATED_MEDIA_ID, mediaId.value())
                .set(USERS.LAST_GENERATED_AT, generatedAt.atOffset(ZoneOffset.UTC))
                .where(USERS.ID.eq(userId.value()))
                .execute();
    }

    @Override
    public void updateQueryFlavor(UserId userId, QueryFlavor flavor) {
        dsl.update(USERS)
                .set(USERS.QUERY_FLAVOR, flavor.name())
                .where(USERS.ID.eq(userId.value()))
                .execute();
    }

    @Override
    public int updatePasswordHashAndIncrementTokenVersion(UserId userId, String passwordHash) {
        Integer updated = dsl.update(USERS)
                .set(USERS.PASSWORD_HASH, passwordHash)
                .set(USERS.TOKEN_VERSION, USERS.TOKEN_VERSION.plus(1))
                .where(USERS.ID.eq(userId.value()))
                .returningResult(USERS.TOKEN_VERSION)
                .fetchOne(USERS.TOKEN_VERSION);
        if (updated == null) {
            throw new IllegalStateException("User not found while updating password: " + userId.value());
        }
        return updated;
    }

    @Override
    public void incrementTokenVersion(UserId userId) {
        dsl.update(USERS)
                .set(USERS.TOKEN_VERSION, USERS.TOKEN_VERSION.plus(1))
                .where(USERS.ID.eq(userId.value()))
                .execute();
    }

    @Override
    public void deleteById(UserId id) {
        dsl.deleteFrom(USER_STREAMING_SUBSCRIPTIONS)
                .where(USER_STREAMING_SUBSCRIPTIONS.USER_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(USERS)
                .where(USERS.ID.eq(id.value()))
                .execute();
    }
}
