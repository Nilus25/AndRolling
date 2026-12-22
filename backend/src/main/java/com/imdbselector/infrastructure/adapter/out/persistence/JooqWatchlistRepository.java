package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistReadRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistLiveSourcesRecord;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistsRecord;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertValuesStep3;
import org.jooq.Query;
import org.jooq.Record1;
import org.jooq.Record12;
import org.jooq.impl.DSL;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistItemsRecord;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_LIVE_SOURCES;

public final class JooqWatchlistRepository implements WatchlistRepository, WatchlistReadRepository {
    private static final int BATCH_SIZE = 500;

    private final DSLContext dsl;

    public JooqWatchlistRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public List<Watchlist> findByOwner(UserId ownerUserId) {
        return mapRows(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.OWNER_USER_ID.eq(ownerUserId.value())
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .orderBy(WATCHLISTS.NAME.asc())
                .fetch());
    }

    @Override
    public List<Watchlist> findByIds(Collection<WatchlistId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<UUID> raw = ids.stream().map(WatchlistId::value).toList();
        return mapRows(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.in(raw)
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .orderBy(WATCHLISTS.NAME.asc())
                .fetch());
    }

    @Override
    public List<Watchlist> findPublicWatchlists() {
        return mapRows(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name())
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .orderBy(WATCHLISTS.NAME.asc())
                .fetch());
    }

    @Override
    public List<WatchlistSummaryProjection> findSummariesByOwner(UserId ownerUserId) {
        return querySummaries(WATCHLISTS.OWNER_USER_ID.eq(ownerUserId.value())
                .and(WATCHLISTS.DELETED_AT.isNull()));
    }

    @Override
    public List<WatchlistSummaryProjection> findSummariesByIds(Collection<WatchlistId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<UUID> raw = ids.stream().map(WatchlistId::value).toList();
        return querySummaries(WATCHLISTS.ID.in(raw)
                .and(WATCHLISTS.DELETED_AT.isNull()));
    }

    @Override
    public List<WatchlistSummaryProjection> findPublicSummaries() {
        return querySummaries(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name())
                .and(WATCHLISTS.DELETED_AT.isNull()));
    }

    @Override
    public List<WatchlistSummaryProjection> findOfficialPublicSummaries() {
        return querySummaries(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name())
                .and(WATCHLISTS.IS_OFFICIAL.isTrue())
                .and(WATCHLISTS.DELETED_AT.isNull()));
    }

    @Override
    public List<WatchlistSummaryProjection> findFriendsVisibleSummariesByOwners(Collection<UserId> ownerUserIds) {
        if (ownerUserIds == null || ownerUserIds.isEmpty()) {
            return List.of();
        }
        List<UUID> rawOwners = ownerUserIds.stream().map(UserId::value).distinct().toList();
        return querySummaries(WATCHLISTS.OWNER_USER_ID.in(rawOwners)
                .and(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.FRIENDS.name()))
                .and(WATCHLISTS.IS_OFFICIAL.isFalse())
                .and(WATCHLISTS.DELETED_AT.isNull()));
    }

    private List<WatchlistSummaryProjection> querySummaries(Condition condition) {
        Field<Integer> itemCountField = DSL.count(WATCHLIST_ITEMS.MEDIA_ID).as("item_count");
        List<Record12<UUID, UUID, String, String, String, OffsetDateTime, OffsetDateTime, Integer, Boolean, Boolean, String, Integer>> rows = dsl
                .select(
                        WATCHLISTS.ID,
                        WATCHLISTS.OWNER_USER_ID,
                        WATCHLISTS.NAME,
                        WATCHLISTS.VISIBILITY,
                        WATCHLISTS.SHARE_CODE,
                        WATCHLISTS.CREATED_AT,
                        WATCHLISTS.UPDATED_AT,
                        itemCountField,
                        WATCHLISTS.IS_OFFICIAL,
                        WATCHLISTS.ROOMS_ENABLED,
                        WATCHLISTS.LIVE_OPERATOR,
                        WATCHLISTS.LIKE_COUNT
                )
                .from(WATCHLISTS)
                .leftJoin(WATCHLIST_ITEMS).on(WATCHLIST_ITEMS.WATCHLIST_ID.eq(WATCHLISTS.ID))
                .where(condition)
                .groupBy(WATCHLISTS.ID)
                .orderBy(WATCHLISTS.NAME.asc())
                .fetch();

        return rows.stream()
                .map(r -> new WatchlistSummaryProjection(
                        new WatchlistId(r.get(WATCHLISTS.ID)),
                        r.get(WATCHLISTS.OWNER_USER_ID) == null ? null : new UserId(r.get(WATCHLISTS.OWNER_USER_ID)),
                        r.get(WATCHLISTS.NAME),
                        WatchlistVisibility.valueOf(r.get(WATCHLISTS.VISIBILITY)),
                        r.get(WATCHLISTS.SHARE_CODE),
                        r.get(itemCountField),
                        r.get(WATCHLISTS.CREATED_AT).toInstant(),
                        r.get(WATCHLISTS.UPDATED_AT).toInstant(),
                        Boolean.TRUE.equals(r.get(WATCHLISTS.IS_OFFICIAL)),
                        !Boolean.FALSE.equals(r.get(WATCHLISTS.ROOMS_ENABLED)),
                        LiveWatchlistOperator.tryFromString(r.get(WATCHLISTS.LIVE_OPERATOR)).orElse(null),
                        r.get(WATCHLISTS.LIKE_COUNT) == null ? 0 : r.get(WATCHLISTS.LIKE_COUNT)
                ))
                .toList();
    }

    @Override
    public Optional<Watchlist> findById(WatchlistId id) {
        return findOne(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(id.value())
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .fetchOne());
    }

    @Override
    public Optional<Watchlist> findByIdIncludingDeleted(WatchlistId id) {
        return findOne(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(id.value()))
                .fetchOne());
    }

    @Override
    public List<WatchlistId> findExpiredDeletedIds(Instant cutoff) {
        OffsetDateTime cutoffTs = cutoff.atOffset(ZoneOffset.UTC);
        return dsl.select(WATCHLISTS.ID)
                .from(WATCHLISTS)
                .where(WATCHLISTS.DELETED_AT.isNotNull()
                        .and(WATCHLISTS.DELETED_AT.le(cutoffTs)))
                .fetch(r -> new WatchlistId(r.value1()));
    }

    @Override
    public Optional<Watchlist> findByOwnerAndName(UserId ownerUserId, String name) {
        return findOne(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.OWNER_USER_ID.eq(ownerUserId.value())
                        .and(DSL.lower(WATCHLISTS.NAME).eq(name.toLowerCase(Locale.ROOT)))
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .fetchOne());
    }

    @Override
    public Optional<Watchlist> findByShareCode(String shareCode) {
        return findOne(dsl.selectFrom(WATCHLISTS)
                .where(WATCHLISTS.SHARE_CODE.eq(shareCode)
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .fetchOne());
    }

    private List<Watchlist> mapRows(List<WatchlistsRecord> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = rows.stream().map(WatchlistsRecord::getId).toList();
        Map<UUID, List<MediaId>> itemsByWatchlist = dsl.selectFrom(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.in(ids))
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(
                        r -> r.get(WATCHLIST_ITEMS.WATCHLIST_ID),
                        Collectors.mapping(r -> new MediaId(r.get(WATCHLIST_ITEMS.MEDIA_ID)), Collectors.toList())
                ));
        List<UUID> liveIds = rows.stream()
                .filter(r -> r.getLiveOperator() != null)
                .map(WatchlistsRecord::getId)
                .toList();
        Map<UUID, List<LiveWatchlistSource>> liveSourcesByWatchlist = fetchLiveSourcesByWatchlistIds(liveIds);

        return rows.stream()
                .map(r -> mapRecord(
                        r,
                        itemsByWatchlist.getOrDefault(r.getId(), List.of()),
                        liveSourcesByWatchlist.getOrDefault(r.getId(), List.of())
                ))
                .toList();
    }

    private Optional<Watchlist> findOne(WatchlistsRecord record) {
        if (record == null) {
            return Optional.empty();
        }
        List<MediaId> ids = record.getLiveOperator() != null
                ? List.of()
                : dsl.select(WATCHLIST_ITEMS.MEDIA_ID)
                        .from(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(record.getId()))
                        .fetch(r -> new MediaId(r.value1()));
        List<LiveWatchlistSource> liveSources = record.getLiveOperator() == null
                ? List.of()
                : fetchLiveSourcesByWatchlistIds(List.of(record.getId())).getOrDefault(record.getId(), List.of());
        return Optional.of(mapRecord(record, ids, liveSources));
    }

    private Map<UUID, List<LiveWatchlistSource>> fetchLiveSourcesByWatchlistIds(Collection<UUID> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<WatchlistLiveSourcesRecord> rows = dsl.selectFrom(WATCHLIST_LIVE_SOURCES)
                .where(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID.in(watchlistIds))
                .orderBy(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID.asc(), WATCHLIST_LIVE_SOURCES.POSITION.asc())
                .fetch();
        Map<UUID, List<LiveWatchlistSource>> result = new HashMap<>();
        for (WatchlistLiveSourcesRecord row : rows) {
            result.computeIfAbsent(row.getWatchlistId(), ignored -> new ArrayList<>())
                    .add(mapLiveSourceRecord(row));
        }
        return result;
    }

    private static LiveWatchlistSource mapLiveSourceRecord(WatchlistLiveSourcesRecord row) {
        if ("VIRTUAL".equalsIgnoreCase(row.getSourceKind())) {
            return new LiveWatchlistSource.Virtual(VirtualWatchlistKind.valueOf(row.getSourceVirtualKind()));
        }
        UUID sourceWatchlistId = row.getSourceWatchlistId();
        if (sourceWatchlistId == null) {
            return LiveWatchlistSource.MISSING;
        }
        return new LiveWatchlistSource.Persisted(new WatchlistId(sourceWatchlistId));
    }

    private Watchlist mapRecord(WatchlistsRecord r, List<MediaId> ids, List<LiveWatchlistSource> liveSources) {
        UUID ownerUuid = r.getOwnerUserId();
        OffsetDateTime deleted = r.getDeletedAt();
        LiveWatchlistDefinition liveDefinition = null;
        if (r.getLiveOperator() != null && !liveSources.isEmpty()) {
            liveDefinition = new LiveWatchlistDefinition(
                    LiveWatchlistOperator.fromString(r.getLiveOperator()),
                    liveSources
            );
        }
        return new Watchlist(
                new WatchlistId(r.getId()),
                ownerUuid == null ? null : new UserId(ownerUuid),
                r.getName(),
                WatchlistVisibility.valueOf(r.getVisibility()),
                r.getShareCode(),
                ids,
                r.getCreatedAt().toInstant(),
                r.getUpdatedAt().toInstant(),
                Boolean.TRUE.equals(r.getIsOfficial()),
                deleted == null ? null : deleted.toInstant(),
                !Boolean.FALSE.equals(r.getRoomsEnabled()),
                liveDefinition
        );
    }

    @Override
    public Map<WatchlistId, LiveWatchlistDefinition> findLiveDefinitionsByWatchlistIds(Collection<WatchlistId> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = ids.stream().filter(Objects::nonNull).map(WatchlistId::value).distinct().toList();
        if (rawIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> operatorsById = dsl.select(WATCHLISTS.ID, WATCHLISTS.LIVE_OPERATOR)
                .from(WATCHLISTS)
                .where(WATCHLISTS.ID.in(rawIds))
                .and(WATCHLISTS.LIVE_OPERATOR.isNotNull())
                .fetchMap(WATCHLISTS.ID, WATCHLISTS.LIVE_OPERATOR);
        if (operatorsById.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<LiveWatchlistSource>> sourcesById = fetchLiveSourcesByWatchlistIds(operatorsById.keySet());
        Map<WatchlistId, LiveWatchlistDefinition> definitions = new HashMap<>();
        for (Map.Entry<UUID, String> entry : operatorsById.entrySet()) {
            List<LiveWatchlistSource> sources = sourcesById.getOrDefault(entry.getKey(), List.of());
            if (!sources.isEmpty()) {
                definitions.put(
                        new WatchlistId(entry.getKey()),
                        new LiveWatchlistDefinition(LiveWatchlistOperator.fromString(entry.getValue()), sources)
                );
            }
        }
        return Map.copyOf(definitions);
    }

    @Override
    public Map<MediaId, Instant> findAddedAtByWatchlist(WatchlistId id) {
        return dsl.select(WATCHLIST_ITEMS.MEDIA_ID, WATCHLIST_ITEMS.ADDED_AT)
                .from(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(id.value()))
                .fetch()
                .stream()
                .collect(Collectors.toMap(
                        r -> new MediaId(r.value1()),
                        r -> r.value2().toInstant(),
                        (a, b) -> a
                ));
    }

    @Override
    public Watchlist save(Watchlist watchlist) {
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            OffsetDateTime created = watchlist.createdAt().atOffset(ZoneOffset.UTC);
            OffsetDateTime updated = watchlist.updatedAt().atOffset(ZoneOffset.UTC);
            OffsetDateTime deleted = watchlist.deletedAt() == null ? null : watchlist.deletedAt().atOffset(ZoneOffset.UTC);
            UUID ownerUuid = watchlist.ownerUserId() == null ? null : watchlist.ownerUserId().value();

            String liveOperator = watchlist.isLiveLinked()
                    ? watchlist.liveDefinition().operator().name()
                    : null;

            tx.insertInto(WATCHLISTS)
                    .set(WATCHLISTS.ID, watchlist.id().value())
                    .set(WATCHLISTS.OWNER_USER_ID, ownerUuid)
                    .set(WATCHLISTS.NAME, watchlist.name())
                    .set(WATCHLISTS.VISIBILITY, watchlist.visibility().name())
                    .set(WATCHLISTS.SHARE_CODE, watchlist.shareCode())
                    .set(WATCHLISTS.IS_OFFICIAL, watchlist.official())
                    .set(WATCHLISTS.ROOMS_ENABLED, watchlist.roomsEnabled())
                    .set(WATCHLISTS.LIVE_OPERATOR, liveOperator)
                    .set(WATCHLISTS.CREATED_AT, created)
                    .set(WATCHLISTS.UPDATED_AT, updated)
                    .set(WATCHLISTS.DELETED_AT, deleted)
                    .onConflict(WATCHLISTS.ID)
                    .doUpdate()
                    .set(WATCHLISTS.NAME, watchlist.name())
                    .set(WATCHLISTS.VISIBILITY, watchlist.visibility().name())
                    .set(WATCHLISTS.SHARE_CODE, watchlist.shareCode())
                    .set(WATCHLISTS.IS_OFFICIAL, watchlist.official())
                    .set(WATCHLISTS.ROOMS_ENABLED, watchlist.roomsEnabled())
                    .set(WATCHLISTS.LIVE_OPERATOR, liveOperator)
                    .set(WATCHLISTS.UPDATED_AT, updated)
                    .set(WATCHLISTS.DELETED_AT, deleted)
                    .execute();

            tx.deleteFrom(WATCHLIST_LIVE_SOURCES)
                    .where(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID.eq(watchlist.id().value()))
                    .execute();

            if (watchlist.isLiveLinked()) {
                List<LiveWatchlistSource> sources = watchlist.liveDefinition().sources();
                for (int i = 0; i < sources.size(); i++) {
                    LiveWatchlistSource source = sources.get(i);
                    switch (source) {
                        case LiveWatchlistSource.Persisted persisted -> tx.insertInto(WATCHLIST_LIVE_SOURCES)
                                .set(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID, watchlist.id().value())
                                .set(WATCHLIST_LIVE_SOURCES.POSITION, (short) i)
                                .set(WATCHLIST_LIVE_SOURCES.SOURCE_KIND, "PERSISTED")
                                .set(WATCHLIST_LIVE_SOURCES.SOURCE_WATCHLIST_ID, persisted.watchlistId().value())
                                .setNull(WATCHLIST_LIVE_SOURCES.SOURCE_VIRTUAL_KIND)
                                .execute();
                        case LiveWatchlistSource.Virtual virtual -> tx.insertInto(WATCHLIST_LIVE_SOURCES)
                                .set(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID, watchlist.id().value())
                                .set(WATCHLIST_LIVE_SOURCES.POSITION, (short) i)
                                .set(WATCHLIST_LIVE_SOURCES.SOURCE_KIND, "VIRTUAL")
                                .setNull(WATCHLIST_LIVE_SOURCES.SOURCE_WATCHLIST_ID)
                                .set(WATCHLIST_LIVE_SOURCES.SOURCE_VIRTUAL_KIND, virtual.kind().name())
                                .execute();
                        case LiveWatchlistSource.Missing ignored -> tx.insertInto(WATCHLIST_LIVE_SOURCES)
                                .set(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID, watchlist.id().value())
                                .set(WATCHLIST_LIVE_SOURCES.POSITION, (short) i)
                                .set(WATCHLIST_LIVE_SOURCES.SOURCE_KIND, "PERSISTED")
                                .setNull(WATCHLIST_LIVE_SOURCES.SOURCE_WATCHLIST_ID)
                                .setNull(WATCHLIST_LIVE_SOURCES.SOURCE_VIRTUAL_KIND)
                                .execute();
                    }
                }
            }

            tx.deleteFrom(WATCHLIST_ITEMS)
                    .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlist.id().value()))
                    .execute();

            if (!watchlist.isLiveLinked()) {
                List<Query> insertQueries = new ArrayList<>(watchlist.mediaItemIds().size());
                for (MediaId mediaId : watchlist.mediaItemIds()) {
                    insertQueries.add(
                            tx.insertInto(WATCHLIST_ITEMS)
                                    .set(WATCHLIST_ITEMS.WATCHLIST_ID, watchlist.id().value())
                                    .set(WATCHLIST_ITEMS.MEDIA_ID, mediaId.value())
                                    .set(WATCHLIST_ITEMS.ADDED_AT, updated)
                                    .onConflictDoNothing()
                    );
                }
                for (int start = 0; start < insertQueries.size(); start += BATCH_SIZE) {
                    int end = Math.min(start + BATCH_SIZE, insertQueries.size());
                    tx.batch(insertQueries.subList(start, end)).execute();
                }
            }
        });
        return watchlist;
    }

    @Override
    public void updateVisibility(WatchlistId id, WatchlistVisibility visibility, String shareCode, Instant updatedAt) {
        int updated = dsl.update(WATCHLISTS)
                .set(WATCHLISTS.VISIBILITY, visibility.name())
                .set(WATCHLISTS.SHARE_CODE, shareCode)
                .set(WATCHLISTS.UPDATED_AT, updatedAt.atOffset(ZoneOffset.UTC))
                .where(WATCHLISTS.ID.eq(id.value()))
                .and(WATCHLISTS.IS_OFFICIAL.isFalse())
                .and(WATCHLISTS.DELETED_AT.isNull())
                .execute();
        if (updated == 0) {
            throw new IllegalStateException("Watchlist cannot change visibility: " + id.value());
        }
    }

    @Override
    public void updateRoomsEnabled(WatchlistId id, boolean roomsEnabled, Instant updatedAt) {
        int updated = dsl.update(WATCHLISTS)
                .set(WATCHLISTS.ROOMS_ENABLED, roomsEnabled)
                .set(WATCHLISTS.UPDATED_AT, updatedAt.atOffset(ZoneOffset.UTC))
                .where(WATCHLISTS.ID.eq(id.value()))
                .and(WATCHLISTS.DELETED_AT.isNull())
                .execute();
        if (updated == 0) {
            throw new IllegalStateException("Watchlist cannot update roomsEnabled: " + id.value());
        }
    }

    @Override
    public boolean addOfficialItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        if (!isOfficialMutable(watchlistId)) {
            return false;
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        int inserted = dsl.insertInto(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.WATCHLIST_ID, watchlistId.value())
                .set(WATCHLIST_ITEMS.MEDIA_ID, mediaId.value())
                .set(WATCHLIST_ITEMS.ADDED_AT, ts)
                .onConflictDoNothing()
                .execute();
        if (inserted > 0) {
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.UPDATED_AT, ts)
                    .where(WATCHLISTS.ID.eq(watchlistId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    @Override
    public boolean removeOfficialItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        if (!isOfficialMutable(watchlistId)) {
            return false;
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        int deleted = dsl.deleteFrom(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlistId.value())
                        .and(WATCHLIST_ITEMS.MEDIA_ID.eq(mediaId.value())))
                .execute();
        if (deleted > 0) {
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.UPDATED_AT, ts)
                    .where(WATCHLISTS.ID.eq(watchlistId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    private boolean isOfficialMutable(WatchlistId watchlistId) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(WATCHLISTS)
                        .where(WATCHLISTS.ID.eq(watchlistId.value()))
                        .and(WATCHLISTS.IS_OFFICIAL.isTrue())
                        .and(WATCHLISTS.DELETED_AT.isNull())
        );
    }

    @Override
    public boolean addItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        if (!isUserMutable(watchlistId)) {
            return false;
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        int inserted = dsl.insertInto(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.WATCHLIST_ID, watchlistId.value())
                .set(WATCHLIST_ITEMS.MEDIA_ID, mediaId.value())
                .set(WATCHLIST_ITEMS.ADDED_AT, ts)
                .onConflictDoNothing()
                .execute();
        if (inserted > 0) {
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.UPDATED_AT, ts)
                    .where(WATCHLISTS.ID.eq(watchlistId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    @Override
    public boolean removeItem(WatchlistId watchlistId, MediaId mediaId, Instant updatedAt) {
        if (!isUserMutable(watchlistId)) {
            return false;
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        int deleted = dsl.deleteFrom(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlistId.value())
                        .and(WATCHLIST_ITEMS.MEDIA_ID.eq(mediaId.value())))
                .execute();
        if (deleted > 0) {
            dsl.update(WATCHLISTS)
                    .set(WATCHLISTS.UPDATED_AT, ts)
                    .where(WATCHLISTS.ID.eq(watchlistId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    @Override
    public List<MediaId> addItems(WatchlistId watchlistId, Collection<MediaId> mediaIds, Instant updatedAt) {
        if (mediaIds == null || mediaIds.isEmpty() || !isUserMutable(watchlistId)) {
            return List.of();
        }
        List<UUID> distinctIds = mediaIds.stream()
                .filter(Objects::nonNull)
                .map(MediaId::value)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return List.of();
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        List<MediaId> insertedIds = new ArrayList<>();
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            for (int start = 0; start < distinctIds.size(); start += BATCH_SIZE) {
                int end = Math.min(start + BATCH_SIZE, distinctIds.size());
                List<UUID> chunk = distinctIds.subList(start, end);
                InsertValuesStep3<WatchlistItemsRecord, UUID, UUID, OffsetDateTime> insertStep = tx.insertInto(
                        WATCHLIST_ITEMS,
                        WATCHLIST_ITEMS.WATCHLIST_ID,
                        WATCHLIST_ITEMS.MEDIA_ID,
                        WATCHLIST_ITEMS.ADDED_AT
                );
                for (UUID mediaUuid : chunk) {
                    insertStep = insertStep.values(watchlistId.value(), mediaUuid, ts);
                }
                List<UUID> chunkInserted = insertStep
                        .onConflict(WATCHLIST_ITEMS.WATCHLIST_ID, WATCHLIST_ITEMS.MEDIA_ID)
                        .doNothing()
                        .returningResult(WATCHLIST_ITEMS.MEDIA_ID)
                        .fetch(Record1::value1);
                for (UUID insertedUuid : chunkInserted) {
                    insertedIds.add(new MediaId(insertedUuid));
                }
            }
            if (!insertedIds.isEmpty()) {
                tx.update(WATCHLISTS)
                        .set(WATCHLISTS.UPDATED_AT, ts)
                        .where(WATCHLISTS.ID.eq(watchlistId.value()))
                        .execute();
            }
        });
        return List.copyOf(insertedIds);
    }

    @Override
    public List<MediaId> removeItems(WatchlistId watchlistId, Collection<MediaId> mediaIds, Instant updatedAt) {
        if (mediaIds == null || mediaIds.isEmpty() || !isUserMutable(watchlistId)) {
            return List.of();
        }
        List<UUID> distinctIds = mediaIds.stream()
                .filter(Objects::nonNull)
                .map(MediaId::value)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return List.of();
        }
        OffsetDateTime ts = updatedAt.atOffset(ZoneOffset.UTC);
        List<MediaId> removedIds = new ArrayList<>();
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            for (int start = 0; start < distinctIds.size(); start += BATCH_SIZE) {
                int end = Math.min(start + BATCH_SIZE, distinctIds.size());
                List<UUID> chunk = distinctIds.subList(start, end);
                List<UUID> chunkDeleted = tx.deleteFrom(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlistId.value())
                                .and(WATCHLIST_ITEMS.MEDIA_ID.in(chunk)))
                        .returningResult(WATCHLIST_ITEMS.MEDIA_ID)
                        .fetch(Record1::value1);
                for (UUID deletedUuid : chunkDeleted) {
                    removedIds.add(new MediaId(deletedUuid));
                }
            }
            if (!removedIds.isEmpty()) {
                tx.update(WATCHLISTS)
                        .set(WATCHLISTS.UPDATED_AT, ts)
                        .where(WATCHLISTS.ID.eq(watchlistId.value()))
                        .execute();
            }
        });
        return List.copyOf(removedIds);
    }

    private boolean isUserMutable(WatchlistId watchlistId) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(WATCHLISTS)
                        .where(WATCHLISTS.ID.eq(watchlistId.value()))
                        .and(WATCHLISTS.IS_OFFICIAL.isFalse())
                        .and(WATCHLISTS.LIVE_OPERATOR.isNull())
                        .and(WATCHLISTS.DELETED_AT.isNull())
        );
    }

    @Override
    public void detachDeletedSourceWatchlist(WatchlistId sourceWatchlistId) {
        if (sourceWatchlistId == null) {
            return;
        }
        dsl.update(WATCHLIST_LIVE_SOURCES)
                .setNull(WATCHLIST_LIVE_SOURCES.SOURCE_WATCHLIST_ID)
                .where(WATCHLIST_LIVE_SOURCES.SOURCE_WATCHLIST_ID.eq(sourceWatchlistId.value()))
                .execute();
    }

    @Override
    public void deleteById(WatchlistId id) {
        detachDeletedSourceWatchlist(id);
        dsl.deleteFrom(WATCHLIST_LIVE_SOURCES)
                .where(WATCHLIST_LIVE_SOURCES.WATCHLIST_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(id.value()))
                .execute();
    }

    @Override
    public long countAll() {
        Integer count = dsl.selectCount()
                .from(WATCHLISTS)
                .where(WATCHLISTS.DELETED_AT.isNull())
                .fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }

    @Override
    public long countOfficial() {
        Integer count = dsl.selectCount()
                .from(WATCHLISTS)
                .where(WATCHLISTS.IS_OFFICIAL.isTrue()
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }
}
