package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistDirectSharesRecord;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;

import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_DIRECT_SHARES;

public final class JooqWatchlistDirectShareRepository implements WatchlistDirectShareRepository {
    private final DSLContext dsl;

    public JooqWatchlistDirectShareRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public boolean isDirectlySharedWith(WatchlistId watchlistId, UserId recipientUserId) {
        if (watchlistId == null || recipientUserId == null) {
            return false;
        }
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(WATCHLIST_DIRECT_SHARES)
                        .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value())
                                .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(recipientUserId.value())))
        );
    }

    @Override
    public Optional<WatchlistShareRole> findRole(WatchlistId watchlistId, UserId recipientUserId) {
        if (watchlistId == null || recipientUserId == null) {
            return Optional.empty();
        }
        String rawRole = dsl.select(WATCHLIST_DIRECT_SHARES.ROLE)
                .from(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value())
                        .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(recipientUserId.value())))
                .fetchOne(WATCHLIST_DIRECT_SHARES.ROLE);
        if (rawRole == null) {
            return Optional.empty();
        }
        return Optional.of(WatchlistShareRole.fromStringOrDefault(rawRole, WatchlistShareRole.VIEWER));
    }

    @Override
    public List<DirectWatchlistShare> findByWatchlist(WatchlistId watchlistId) {
        return dsl.selectFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value()))
                .orderBy(WATCHLIST_DIRECT_SHARES.SHARED_AT.asc())
                .fetch(JooqWatchlistDirectShareRepository::mapRecord);
    }

    @Override
    public List<DirectWatchlistShare> findByRecipient(UserId recipientUserId) {
        return dsl.selectFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(recipientUserId.value()))
                .orderBy(WATCHLIST_DIRECT_SHARES.SHARED_AT.desc())
                .fetch(JooqWatchlistDirectShareRepository::mapRecord);
    }

    @Override
    public List<DirectWatchlistShare> findBySharedBy(UserId ownerUserId) {
        return dsl.selectFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.SHARED_BY_USER_ID.eq(ownerUserId.value()))
                .orderBy(WATCHLIST_DIRECT_SHARES.SHARED_AT.asc())
                .fetch(JooqWatchlistDirectShareRepository::mapRecord);
    }

    @Override
    public Map<WatchlistId, Integer> countByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = watchlistIds.stream().map(WatchlistId::value).distinct().toList();
        Field<Integer> shareCountField = DSL.count(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID).as("share_count");
        Map<WatchlistId, Integer> counts = new HashMap<>();
        dsl.select(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID, shareCountField)
                .from(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.in(rawIds))
                .groupBy(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID)
                .fetch()
                .forEach(row -> counts.put(
                        new WatchlistId(row.get(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID)),
                        row.get(shareCountField)
                ));
        return counts;
    }

    @Override
    public void share(DirectWatchlistShare share) {
        dsl.insertInto(WATCHLIST_DIRECT_SHARES)
                .set(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID, share.watchlistId().value())
                .set(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID, share.recipientUserId().value())
                .set(WATCHLIST_DIRECT_SHARES.SHARED_BY_USER_ID, share.sharedByUserId().value())
                .set(WATCHLIST_DIRECT_SHARES.ROLE, share.role().name())
                .set(WATCHLIST_DIRECT_SHARES.SHARED_AT, share.sharedAt().atOffset(ZoneOffset.UTC))
                .onConflict(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID, WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID)
                .doUpdate()
                .set(WATCHLIST_DIRECT_SHARES.ROLE, share.role().name())
                .execute();
    }

    @Override
    public boolean updateRole(WatchlistId watchlistId, UserId recipientUserId, WatchlistShareRole role) {
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(recipientUserId, "recipientUserId must not be null");
        Objects.requireNonNull(role, "role must not be null");
        return dsl.update(WATCHLIST_DIRECT_SHARES)
                .set(WATCHLIST_DIRECT_SHARES.ROLE, role.name())
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value())
                        .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(recipientUserId.value())))
                .execute() > 0;
    }

    @Override
    public boolean revoke(WatchlistId watchlistId, UserId recipientUserId) {
        return dsl.deleteFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value())
                        .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(recipientUserId.value())))
                .execute() > 0;
    }

    @Override
    public List<WatchlistId> deleteBetweenUsers(UserId firstUserId, UserId secondUserId) {
        UUID first = firstUserId.value();
        UUID second = secondUserId.value();
        return dsl.deleteFrom(WATCHLIST_DIRECT_SHARES)
                .where(
                        WATCHLIST_DIRECT_SHARES.SHARED_BY_USER_ID.eq(first)
                                .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(second))
                                .or(WATCHLIST_DIRECT_SHARES.SHARED_BY_USER_ID.eq(second)
                                        .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(first)))
                )
                .returningResult(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID)
                .fetch(row -> new WatchlistId(row.value1()));
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        dsl.deleteFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }

    @Override
    public void deleteAllForUser(UserId userId) {
        UUID rawId = userId.value();
        dsl.deleteFrom(WATCHLIST_DIRECT_SHARES)
                .where(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(rawId)
                        .or(WATCHLIST_DIRECT_SHARES.SHARED_BY_USER_ID.eq(rawId)))
                .execute();
    }

    private static DirectWatchlistShare mapRecord(WatchlistDirectSharesRecord record) {
        return new DirectWatchlistShare(
                new WatchlistId(record.getWatchlistId()),
                new UserId(record.getRecipientUserId()),
                new UserId(record.getSharedByUserId()),
                WatchlistShareRole.fromStringOrDefault(record.getRole(), WatchlistShareRole.VIEWER),
                record.getSharedAt().toInstant()
        );
    }
}
