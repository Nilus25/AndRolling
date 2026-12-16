package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.valueobject.FriendshipStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.jooq.tables.records.FriendshipsRecord;
import org.jooq.DSLContext;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.FRIENDSHIPS;

public final class JooqFriendshipRepository implements FriendshipRepository {
    private final DSLContext dsl;

    public JooqFriendshipRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Optional<Friendship> findBetween(UserId first, UserId second) {
        if (first == null || second == null || first.equals(second)) {
            return Optional.empty();
        }
        UserId low = Friendship.lowOf(first, second);
        UserId high = Friendship.highOf(first, second);
        FriendshipsRecord record = dsl.selectFrom(FRIENDSHIPS)
                .where(FRIENDSHIPS.USER_LOW_ID.eq(low.value())
                        .and(FRIENDSHIPS.USER_HIGH_ID.eq(high.value())))
                .fetchOne();
        return Optional.ofNullable(record).map(JooqFriendshipRepository::mapRecord);
    }

    @Override
    public boolean areFriends(UserId first, UserId second) {
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        UserId low = Friendship.lowOf(first, second);
        UserId high = Friendship.highOf(first, second);
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(FRIENDSHIPS)
                        .where(FRIENDSHIPS.USER_LOW_ID.eq(low.value())
                                .and(FRIENDSHIPS.USER_HIGH_ID.eq(high.value()))
                                .and(FRIENDSHIPS.STATUS.eq(FriendshipStatus.ACCEPTED.name())))
        );
    }

    @Override
    public List<Friendship> findAllForUser(UserId userId) {
        UUID rawId = userId.value();
        return dsl.selectFrom(FRIENDSHIPS)
                .where(FRIENDSHIPS.USER_LOW_ID.eq(rawId)
                        .or(FRIENDSHIPS.USER_HIGH_ID.eq(rawId)))
                .fetch(JooqFriendshipRepository::mapRecord);
    }

    @Override
    public Set<UserId> findAcceptedFriendIds(UserId userId) {
        UUID rawId = userId.value();
        Set<UserId> result = new LinkedHashSet<>();
        dsl.select(FRIENDSHIPS.USER_LOW_ID, FRIENDSHIPS.USER_HIGH_ID)
                .from(FRIENDSHIPS)
                .where(FRIENDSHIPS.STATUS.eq(FriendshipStatus.ACCEPTED.name())
                        .and(FRIENDSHIPS.USER_LOW_ID.eq(rawId).or(FRIENDSHIPS.USER_HIGH_ID.eq(rawId))))
                .fetch()
                .forEach(row -> {
                    UUID low = row.get(FRIENDSHIPS.USER_LOW_ID);
                    UUID high = row.get(FRIENDSHIPS.USER_HIGH_ID);
                    result.add(new UserId(rawId.equals(low) ? high : low));
                });
        return result;
    }

    @Override
    public long countAcceptedForUser(UserId userId) {
        UUID rawId = userId.value();
        Integer count = dsl.selectCount()
                .from(FRIENDSHIPS)
                .where(FRIENDSHIPS.STATUS.eq(FriendshipStatus.ACCEPTED.name())
                        .and(FRIENDSHIPS.USER_LOW_ID.eq(rawId).or(FRIENDSHIPS.USER_HIGH_ID.eq(rawId))))
                .fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }

    @Override
    public long countPendingOutgoingForUser(UserId userId) {
        Integer count = dsl.selectCount()
                .from(FRIENDSHIPS)
                .where(FRIENDSHIPS.STATUS.eq(FriendshipStatus.PENDING.name())
                        .and(FRIENDSHIPS.REQUESTER_ID.eq(userId.value())))
                .fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }

    @Override
    public Friendship save(Friendship friendship) {
        OffsetDateTime created = friendship.createdAt().atOffset(ZoneOffset.UTC);
        OffsetDateTime responded = friendship.respondedAt() == null
                ? null
                : friendship.respondedAt().atOffset(ZoneOffset.UTC);
        dsl.insertInto(FRIENDSHIPS)
                .set(FRIENDSHIPS.USER_LOW_ID, friendship.userLowId().value())
                .set(FRIENDSHIPS.USER_HIGH_ID, friendship.userHighId().value())
                .set(FRIENDSHIPS.REQUESTER_ID, friendship.requesterId().value())
                .set(FRIENDSHIPS.STATUS, friendship.status().name())
                .set(FRIENDSHIPS.CREATED_AT, created)
                .set(FRIENDSHIPS.RESPONDED_AT, responded)
                .onConflict(FRIENDSHIPS.USER_LOW_ID, FRIENDSHIPS.USER_HIGH_ID)
                .doUpdate()
                .set(FRIENDSHIPS.REQUESTER_ID, friendship.requesterId().value())
                .set(FRIENDSHIPS.STATUS, friendship.status().name())
                .set(FRIENDSHIPS.RESPONDED_AT, responded)
                .execute();
        return friendship;
    }

    @Override
    public boolean deleteBetween(UserId first, UserId second) {
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        UserId low = Friendship.lowOf(first, second);
        UserId high = Friendship.highOf(first, second);
        return dsl.deleteFrom(FRIENDSHIPS)
                .where(FRIENDSHIPS.USER_LOW_ID.eq(low.value())
                        .and(FRIENDSHIPS.USER_HIGH_ID.eq(high.value())))
                .execute() > 0;
    }

    @Override
    public void deleteAllForUser(UserId userId) {
        UUID rawId = userId.value();
        dsl.deleteFrom(FRIENDSHIPS)
                .where(FRIENDSHIPS.USER_LOW_ID.eq(rawId)
                        .or(FRIENDSHIPS.USER_HIGH_ID.eq(rawId)))
                .execute();
    }

    private static Friendship mapRecord(FriendshipsRecord record) {
        OffsetDateTime responded = record.getRespondedAt();
        return new Friendship(
                new UserId(record.getUserLowId()),
                new UserId(record.getUserHighId()),
                new UserId(record.getRequesterId()),
                FriendshipStatus.valueOf(record.getStatus()),
                record.getCreatedAt().toInstant(),
                responded == null ? null : responded.toInstant()
        );
    }
}
