package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistsRecord;
import org.jooq.DSLContext;
import org.jooq.Record1;
import org.jooq.Record2;
import org.jooq.impl.DSL;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_LIKES;

public final class JooqWatchlistLikeRepository implements WatchlistLikeRepository {
    private final DSLContext dsl;

    public JooqWatchlistLikeRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public LikeToggleResult toggleLike(UserId userId, WatchlistId watchlistId, Instant likedAt) {
        WatchlistsRecord locked = dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(watchlistId.value()))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            throw new ResourceNotFoundException("Watchlist not found: " + watchlistId.value());
        }
        int deleted = dsl.deleteFrom(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.WATCHLIST_ID.eq(watchlistId.value()))
                .and(WATCHLIST_LIKES.USER_ID.eq(userId.value()))
                .execute();
        int currentCount = locked.getLikeCount() == null ? 0 : locked.getLikeCount();
        int nextCount;
        boolean liked;
        if (deleted > 0) {
            nextCount = Math.max(0, currentCount - 1);
            liked = false;
        } else {
            dsl.insertInto(WATCHLIST_LIKES)
                    .set(WATCHLIST_LIKES.WATCHLIST_ID, watchlistId.value())
                    .set(WATCHLIST_LIKES.USER_ID, userId.value())
                    .set(WATCHLIST_LIKES.LIKED_AT, likedAt.atOffset(ZoneOffset.UTC))
                    .execute();
            nextCount = currentCount + 1;
            liked = true;
        }
        dsl.update(WATCHLISTS)
                .set(WATCHLISTS.LIKE_COUNT, nextCount)
                .where(WATCHLISTS.ID.eq(watchlistId.value()))
                .execute();
        return new LikeToggleResult(liked, nextCount);
    }

    @Override
    public boolean addLikeIdempotent(UserId userId, WatchlistId watchlistId, Instant likedAt) {
        WatchlistsRecord locked = dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(watchlistId.value()))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            return false;
        }
        int inserted = dsl.insertInto(WATCHLIST_LIKES)
                .set(WATCHLIST_LIKES.WATCHLIST_ID, watchlistId.value())
                .set(WATCHLIST_LIKES.USER_ID, userId.value())
                .set(WATCHLIST_LIKES.LIKED_AT, likedAt.atOffset(ZoneOffset.UTC))
                .onConflictDoNothing()
                .execute();
        if (inserted > 0) {
            int currentCount = locked.getLikeCount() == null ? 0 : locked.getLikeCount();
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.LIKE_COUNT, currentCount + 1)
                    .where(WATCHLISTS.ID.eq(watchlistId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    @Override
    public Set<WatchlistId> findLikedWatchlistIds(UserId userId, Collection<WatchlistId> watchlistIds) {
        if (userId == null || watchlistIds == null || watchlistIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> rawIds = watchlistIds.stream()
                .filter(Objects::nonNull)
                .map(WatchlistId::value)
                .distinct()
                .toList();
        if (rawIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> likedIds = dsl.select(WATCHLIST_LIKES.WATCHLIST_ID)
                .from(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.USER_ID.eq(userId.value()))
                .and(WATCHLIST_LIKES.WATCHLIST_ID.in(rawIds))
                .fetch(Record1::value1);
        Set<WatchlistId> result = new HashSet<>(likedIds.size());
        for (UUID id : likedIds) {
            result.add(new WatchlistId(id));
        }
        return Set.copyOf(result);
    }

    @Override
    public List<LikedWatchlistRecord> findLikedWatchlistsByUser(UserId userId) {
        if (userId == null) {
            return List.of();
        }
        List<Record2<UUID, OffsetDateTime>> rows = dsl.select(
                        WATCHLIST_LIKES.WATCHLIST_ID,
                        WATCHLIST_LIKES.LIKED_AT
                )
                .from(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.USER_ID.eq(userId.value()))
                .orderBy(WATCHLIST_LIKES.LIKED_AT.desc(), WATCHLIST_LIKES.WATCHLIST_ID.asc())
                .fetch();
        return rows.stream()
                .map(row -> new LikedWatchlistRecord(
                        new WatchlistId(row.value1()),
                        row.value2().toInstant()
                ))
                .toList();
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        if (watchlistId == null) {
            return;
        }
        dsl.deleteFrom(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }

    @Override
    public void deleteAllByUserAndAdjustLikeCounts(UserId userId) {
        if (userId == null) {
            return;
        }
        List<UUID> likedWatchlistIds = dsl.select(WATCHLIST_LIKES.WATCHLIST_ID)
                .from(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.USER_ID.eq(userId.value()))
                .orderBy(WATCHLIST_LIKES.WATCHLIST_ID.asc())
                .fetch(Record1::value1);
        if (likedWatchlistIds.isEmpty()) {
            return;
        }
        dsl.select(WATCHLISTS.ID)
                .from(WATCHLISTS)
                .where(WATCHLISTS.ID.in(likedWatchlistIds))
                .orderBy(WATCHLISTS.ID.asc())
                .forUpdate()
                .fetch();
        List<UUID> deletedWatchlistIds = dsl.deleteFrom(WATCHLIST_LIKES)
                .where(WATCHLIST_LIKES.USER_ID.eq(userId.value()))
                .and(WATCHLIST_LIKES.WATCHLIST_ID.in(likedWatchlistIds))
                .returningResult(WATCHLIST_LIKES.WATCHLIST_ID)
                .fetch(Record1::value1);
        if (!deletedWatchlistIds.isEmpty()) {
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.LIKE_COUNT, DSL.greatest(DSL.inline(0), WATCHLISTS.LIKE_COUNT.minus(1)))
                    .where(WATCHLISTS.ID.in(deletedWatchlistIds))
                    .execute();
        }
    }
}
