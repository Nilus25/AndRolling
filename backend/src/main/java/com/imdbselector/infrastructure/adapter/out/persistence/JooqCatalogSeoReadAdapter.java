package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.jooq.DSLContext;
import org.jooq.Record3;
import org.jooq.Record4;
import org.jooq.Record5;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqCatalogSeoReadAdapter implements CatalogSeoReadPort {
    private final DSLContext dsl;

    public JooqCatalogSeoReadAdapter(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public long countIndexableMedia() {
        Long count = dsl.selectCount()
                .from(MEDIA_ITEMS)
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public List<SitemapMediaEntry> findSitemapMediaPage(int offset, int limit) {
        if (offset < 0 || limit <= 0) {
            return List.of();
        }
        return dsl.select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.UPDATED_AT
                )
                .from(MEDIA_ITEMS)
                .orderBy(MEDIA_ITEMS.ID.asc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapSitemapMedia);
    }

    @Override
    public List<SitemapWatchlistEntry> findSitemapPublicWatchlists() {
        return dsl.select(
                        WATCHLISTS.ID,
                        WATCHLISTS.NAME,
                        WATCHLISTS.UPDATED_AT
                )
                .from(WATCHLISTS)
                .where(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name())
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .orderBy(WATCHLISTS.IS_OFFICIAL.desc(), WATCHLISTS.NAME.asc())
                .fetch(this::mapSitemapWatchlist);
    }

    @Override
    public Optional<PublicWatchlistSeoDetails> findPublicWatchlistDetails(WatchlistId id, int previewLimit) {
        Objects.requireNonNull(id, "id must not be null");
        Record4<UUID, String, Boolean, OffsetDateTime> header = dsl.select(
                        WATCHLISTS.ID,
                        WATCHLISTS.NAME,
                        WATCHLISTS.IS_OFFICIAL,
                        WATCHLISTS.UPDATED_AT
                )
                .from(WATCHLISTS)
                .where(WATCHLISTS.ID.eq(id.value())
                        .and(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name()))
                        .and(WATCHLISTS.DELETED_AT.isNull()))
                .fetchOne();
        if (header == null) {
            return Optional.empty();
        }
        Integer totalCount = dsl.selectCount()
                .from(WATCHLIST_ITEMS)
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(id.value()))
                .fetchOne(0, Integer.class);
        List<PublicWatchlistPreviewItem> previewItems = dsl.select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_TYPES.CODE
                )
                .from(WATCHLIST_ITEMS)
                .join(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(WATCHLIST_ITEMS.MEDIA_ID))
                .join(MEDIA_TYPES).on(MEDIA_TYPES.ID.eq(MEDIA_ITEMS.MEDIA_TYPE_ID))
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(id.value()))
                .orderBy(WATCHLIST_ITEMS.ADDED_AT.asc(), MEDIA_ITEMS.TITLE.asc())
                .limit(Math.max(1, previewLimit))
                .fetch(this::mapPreviewItem);
        Instant updatedAt = header.value4() != null ? header.value4().toInstant() : null;
        return Optional.of(new PublicWatchlistSeoDetails(
                new WatchlistId(header.value1()),
                header.value2(),
                Boolean.TRUE.equals(header.value3()),
                updatedAt,
                totalCount == null ? 0 : totalCount,
                previewItems
        ));
    }

    private SitemapMediaEntry mapSitemapMedia(Record4<UUID, String, Integer, OffsetDateTime> row) {
        ReleaseYear year = toReleaseYear(row.value3());
        Instant updatedAt = row.value4() != null ? row.value4().toInstant() : null;
        return new SitemapMediaEntry(new MediaId(row.value1()), row.value2(), year, updatedAt);
    }

    private SitemapWatchlistEntry mapSitemapWatchlist(Record3<UUID, String, OffsetDateTime> row) {
        Instant updatedAt = row.value3() != null ? row.value3().toInstant() : null;
        return new SitemapWatchlistEntry(new WatchlistId(row.value1()), row.value2(), updatedAt);
    }

    private PublicWatchlistPreviewItem mapPreviewItem(Record5<UUID, String, Integer, String, String> row) {
        return new PublicWatchlistPreviewItem(
                new MediaId(row.value1()),
                row.value2(),
                toReleaseYear(row.value3()),
                row.value4(),
                MediaType.fromLabel(row.value5())
        );
    }

    private static ReleaseYear toReleaseYear(Integer rawYear) {
        if (rawYear == null) {
            return null;
        }
        try {
            return new ReleaseYear(rawYear);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
