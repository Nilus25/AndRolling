package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record2;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.USER_MEDIA_RATINGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_REVIEWS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;

public final class JooqVirtualWatchlistReadAdapter implements VirtualWatchlistReadPort {
    private final DSLContext dsl;

    public JooqVirtualWatchlistReadAdapter(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public List<MediaId> findMediaIds(UserId userId, VirtualWatchlistKind kind) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(kind, "kind must not be null");

        return switch (kind) {
            case SEEN -> dsl.select(USER_SEEN_MEDIA.MEDIA_ID)
                    .from(USER_SEEN_MEDIA)
                    .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                            .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name())))
                    .orderBy(USER_SEEN_MEDIA.SEEN_AT.desc())
                    .fetch(r -> new MediaId(r.value1()));
            case IN_PROGRESS -> dsl.select(USER_SEEN_MEDIA.MEDIA_ID)
                    .from(USER_SEEN_MEDIA)
                    .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value())
                            .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.IN_PROGRESS.name())))
                    .orderBy(USER_SEEN_MEDIA.SEEN_AT.desc())
                    .fetch(r -> new MediaId(r.value1()));
            case REVIEWED -> findReviewedMediaIds(userId);
        };
    }

    @Override
    public Map<VirtualWatchlistKind, Integer> countByKind(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Map<VirtualWatchlistKind, Integer> counts = new EnumMap<>(VirtualWatchlistKind.class);
        counts.put(VirtualWatchlistKind.SEEN, 0);
        counts.put(VirtualWatchlistKind.IN_PROGRESS, 0);
        counts.put(VirtualWatchlistKind.REVIEWED, 0);

        dsl.select(USER_SEEN_MEDIA.STATUS, DSL.count())
                .from(USER_SEEN_MEDIA)
                .where(USER_SEEN_MEDIA.USER_ID.eq(userId.value()))
                .groupBy(USER_SEEN_MEDIA.STATUS)
                .fetch()
                .forEach(r -> {
                    String status = r.value1();
                    int count = r.value2() == null ? 0 : r.value2();
                    if (ProgressStatus.SEEN.name().equals(status)) {
                        counts.put(VirtualWatchlistKind.SEEN, count);
                    } else if (ProgressStatus.IN_PROGRESS.name().equals(status)) {
                        counts.put(VirtualWatchlistKind.IN_PROGRESS, count);
                    }
                });

        int reviewedCount = findReviewedMediaIds(userId).size();
        counts.put(VirtualWatchlistKind.REVIEWED, reviewedCount);
        return counts;
    }

    private List<MediaId> findReviewedMediaIds(UserId userId) {
        Field<UUID> mediaIdField = DSL.field("media_id", UUID.class);
        Field<OffsetDateTime> updatedAtField = DSL.field("updated_at", OffsetDateTime.class);

        Table<Record2<UUID, OffsetDateTime>> unionTable = dsl
                .select(USER_MEDIA_RATINGS.MEDIA_ID.as("media_id"), USER_MEDIA_RATINGS.UPDATED_AT.as("updated_at"))
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .unionAll(
                        dsl.select(USER_REVIEWS.MEDIA_ID.as("media_id"), USER_REVIEWS.UPDATED_AT.as("updated_at"))
                                .from(USER_REVIEWS)
                                .where(USER_REVIEWS.USER_ID.eq(userId.value()))
                )
                .asTable("reviewed_union");

        return dsl.select(unionTable.field(mediaIdField))
                .from(unionTable)
                .groupBy(unionTable.field(mediaIdField))
                .orderBy(DSL.max(unionTable.field(updatedAtField)).desc())
                .fetch(r -> new MediaId(r.value1()));
    }
}
