package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.infrastructure.jooq.tables.records.CatalogSyncStateRecord;
import org.jooq.DSLContext;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static com.imdbselector.infrastructure.jooq.Tables.CATALOG_SYNC_STATE;

public final class JooqCatalogSyncStateRepository implements CatalogSyncStateRepository {
    private final DSLContext dsl;

    public JooqCatalogSyncStateRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Optional<SyncState> findByFeedName(String feedName) {
        if (feedName == null || feedName.isBlank()) {
            return Optional.empty();
        }
        return dsl.selectFrom(CATALOG_SYNC_STATE)
                .where(CATALOG_SYNC_STATE.FEED_NAME.eq(feedName))
                .fetchOptional(JooqCatalogSyncStateRepository::mapRecord);
    }

    @Override
    public List<SyncState> findAll() {
        return dsl.selectFrom(CATALOG_SYNC_STATE)
                .orderBy(CATALOG_SYNC_STATE.FEED_NAME.asc())
                .fetch(JooqCatalogSyncStateRepository::mapRecord);
    }

    @Override
    public void save(SyncState state) {
        Objects.requireNonNull(state, "state must not be null");
        if (state.feedName() == null || state.feedName().isBlank()) {
            throw new IllegalArgumentException("feedName must not be blank");
        }
        if (state.nextPage() < 1) {
            throw new IllegalArgumentException("nextPage must be >= 1");
        }
        OffsetDateTime lastRunAt = state.lastRunAt() == null
                ? null
                : state.lastRunAt().atOffset(ZoneOffset.UTC);

        dsl.insertInto(CATALOG_SYNC_STATE)
                .set(CATALOG_SYNC_STATE.FEED_NAME, state.feedName())
                .set(CATALOG_SYNC_STATE.NEXT_PAGE, state.nextPage())
                .set(CATALOG_SYNC_STATE.LAST_RUN_AT, lastRunAt)
                .onConflict(CATALOG_SYNC_STATE.FEED_NAME)
                .doUpdate()
                .set(CATALOG_SYNC_STATE.NEXT_PAGE, state.nextPage())
                .set(CATALOG_SYNC_STATE.LAST_RUN_AT, lastRunAt)
                .execute();
    }

    private static SyncState mapRecord(CatalogSyncStateRecord record) {
        OffsetDateTime lastRunAt = record.getLastRunAt();
        return new SyncState(
                record.getFeedName(),
                record.getNextPage(),
                lastRunAt == null ? null : lastRunAt.toInstant()
        );
    }
}
