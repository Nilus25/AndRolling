package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.LegacyMigrationUserReader;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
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
        Map<UUID, Set<MediaId>> seenByUser = dsl.selectFrom(USER_SEEN_MEDIA)
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(
                        r -> r.get(USER_SEEN_MEDIA.USER_ID),
                        Collectors.mapping(r -> new MediaId(r.get(USER_SEEN_MEDIA.MEDIA_ID)), Collectors.toSet())
                ));

        return rows.map(r -> mapUser(r, seenByUser.getOrDefault(r.getId(), Set.of())));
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
        Field<Integer> seenCountField = DSL.countDistinct(USER_SEEN_MEDIA.MEDIA_ID).as("seen_count");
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
        Set<MediaId> seen = dsl.select(USER_SEEN_MEDIA.MEDIA_ID)
                .from(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(record.getId()))
                .orderBy(USER_SEEN_MEDIA.SEEN_AT.desc(), USER_SEEN_MEDIA.MEDIA_ID.asc())
                .fetch(r -> new MediaId(r.value1()))
                .stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));

        return Optional.of(mapUser(record, seen));
    }

    private User mapUser(UsersRecord record, Set<MediaId> seen) {
        UUID lastId = record.getLastGeneratedMediaId();
        OffsetDateTime lastAt = record.getLastGeneratedAt();
        Integer rawVersion = record.getTokenVersion();
        return new User(
                new UserId(record.getId()),
                record.getName(),
                record.getPasswordHash(),
                seen,
                lastId == null ? null : new MediaId(lastId),
                lastAt == null ? null : lastAt.toInstant(),
                record.getCreatedAt().toInstant(),
                QueryFlavor.fromString(record.getQueryFlavor()),
                rawVersion == null ? 0 : rawVersion,
                UserRole.fromString(record.getRole())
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
                    .onConflict(USERS.ID)
                    .doUpdate()
                    .set(USERS.NAME, user.name())
                    .set(USERS.PASSWORD_HASH, user.passwordHash())
                    .set(USERS.LAST_GENERATED_MEDIA_ID, lastGenId)
                    .set(USERS.LAST_GENERATED_AT, lastGenAt)
                    .set(USERS.QUERY_FLAVOR, user.queryFlavor().name())
                    .set(USERS.TOKEN_VERSION, user.tokenVersion())
                    .set(USERS.ROLE, user.role().name())
                    .execute();

            Set<UUID> seenRawIds = user.seenMediaIds().stream()
                    .map(MediaId::value)
                    .collect(Collectors.toSet());

            if (seenRawIds.isEmpty()) {
                tx.deleteFrom(USER_SEEN_MEDIA)
                        .where(USER_SEEN_MEDIA.USER_ID.eq(user.id().value()))
                        .execute();
            } else {
                tx.deleteFrom(USER_SEEN_MEDIA)
                        .where(USER_SEEN_MEDIA.USER_ID.eq(user.id().value())
                                .and(USER_SEEN_MEDIA.MEDIA_ID.notIn(seenRawIds)))
                        .execute();
            }

            List<Query> insertQueries = new ArrayList<>(user.seenMediaIds().size());
            for (MediaId mediaId : user.seenMediaIds()) {
                insertQueries.add(
                        tx.insertInto(USER_SEEN_MEDIA)
                                .set(USER_SEEN_MEDIA.USER_ID, user.id().value())
                                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                                .set(USER_SEEN_MEDIA.SEEN_AT, now)
                                .onConflictDoNothing()
                );
            }
            for (int start = 0; start < insertQueries.size(); start += BATCH_SIZE) {
                int end = Math.min(start + BATCH_SIZE, insertQueries.size());
                tx.batch(insertQueries.subList(start, end)).execute();
            }
        });
        return user;
    }

    @Override
    public void addSeenMedia(UserId userId, MediaId mediaId, Instant seenAt) {
        dsl.insertInto(USER_SEEN_MEDIA)
                .set(USER_SEEN_MEDIA.USER_ID, userId.value())
                .set(USER_SEEN_MEDIA.MEDIA_ID, mediaId.value())
                .set(USER_SEEN_MEDIA.SEEN_AT, seenAt.atOffset(ZoneOffset.UTC))
                .onConflictDoNothing()
                .execute();
    }

    @Override
    public void removeSeenMedia(UserId userId, MediaId mediaId) {
        dsl.deleteFrom(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                        .and(USER_SEEN_MEDIA.MEDIA_ID.eq(mediaId.value())))
                .execute();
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
        dsl.deleteFrom(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(USERS)
                .where(USERS.ID.eq(id.value()))
                .execute();
    }
}
