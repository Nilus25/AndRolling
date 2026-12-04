package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;
import org.jooq.DSLContext;

import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_PINS;

public final class JooqWatchlistPinRepository implements WatchlistPinRepository {
    private final DSLContext dsl;

    public JooqWatchlistPinRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Set<WatchlistId> findPinnedWatchlistIds(UserId userId) {
        return new LinkedHashSet<>(dsl.select(WATCHLIST_PINS.WATCHLIST_ID)
                .from(WATCHLIST_PINS)
                .where(WATCHLIST_PINS.USER_ID.eq(userId.value()))
                .orderBy(WATCHLIST_PINS.PINNED_AT.asc())
                .fetch(r -> new WatchlistId(r.value1())));
    }

    @Override
    public int countPinnedByUser(UserId userId) {
        Integer count = dsl.selectCount()
                .from(WATCHLIST_PINS)
                .where(WATCHLIST_PINS.USER_ID.eq(userId.value()))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public boolean isPinned(UserId userId, WatchlistId watchlistId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(WATCHLIST_PINS)
                .where(WATCHLIST_PINS.USER_ID.eq(userId.value())
                        .and(WATCHLIST_PINS.WATCHLIST_ID.eq(watchlistId.value()))));
    }

    @Override
    public void pin(WatchlistPin pin) {
        Objects.requireNonNull(pin, "pin must not be null");
        dsl.insertInto(WATCHLIST_PINS)
                .set(WATCHLIST_PINS.USER_ID, pin.userId().value())
                .set(WATCHLIST_PINS.WATCHLIST_ID, pin.watchlistId().value())
                .set(WATCHLIST_PINS.PINNED_AT, pin.pinnedAt().atOffset(ZoneOffset.UTC))
                .onConflictDoNothing()
                .execute();
    }

    @Override
    public void unpin(UserId userId, WatchlistId watchlistId) {
        dsl.deleteFrom(WATCHLIST_PINS)
                .where(WATCHLIST_PINS.USER_ID.eq(userId.value())
                        .and(WATCHLIST_PINS.WATCHLIST_ID.eq(watchlistId.value())))
                .execute();
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        dsl.deleteFrom(WATCHLIST_PINS)
                .where(WATCHLIST_PINS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }
}
