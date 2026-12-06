package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqCatalogSearchReadAdapter implements CatalogSearchReadPort {
    private final DSLContext dsl;

    public JooqCatalogSearchReadAdapter(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
        if (limit <= 0 || offset < 0) {
            return new LocalBrowsePage(List.of(), false);
        }
        Result<? extends Record> rows = dsl.select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TMDB_ID,
                        MEDIA_TYPES.CODE,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.ORIGINAL_TITLE,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_ITEMS.IMDB_RATING,
                        MEDIA_ITEMS.TMDB_RATING,
                        MEDIA_ITEMS.APP_RATING_SUM,
                        MEDIA_ITEMS.APP_RATING_COUNT,
                        MEDIA_ITEMS.TMDB_POPULARITY,
                        MEDIA_ITEMS.OVERVIEW
                )
                .from(MEDIA_ITEMS)
                .join(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(typeCondition(typeFilter))
                .orderBy(
                        MEDIA_ITEMS.TMDB_POPULARITY.desc().nullsLast(),
                        MEDIA_ITEMS.IMDB_VOTES.desc().nullsLast(),
                        MEDIA_ITEMS.ID.asc()
                )
                .limit(limit + 1)
                .offset(offset)
                .fetch();

        boolean hasMore = rows.size() > limit;
        int take = Math.min(rows.size(), limit);
        List<LocalSearchHit> hits = new ArrayList<>(take);
        for (int i = 0; i < take; i++) {
            hits.add(mapHit(rows.get(i)));
        }
        return new LocalBrowsePage(List.copyOf(hits), hasMore);
    }

    @Override
    public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return List.of();
        }
        String trimmed = query.trim();
        String containsPattern = "%" + escapeLike(trimmed) + "%";
        String prefixPattern = escapeLike(trimmed) + "%";

        Condition titleMatch = MEDIA_ITEMS.TITLE.likeIgnoreCase(containsPattern, '\\')
                .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(containsPattern, '\\'));
        Condition directorMatch = MEDIA_ITEMS.DIRECTOR.likeIgnoreCase(containsPattern, '\\');
        Condition peopleMatch = DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_CREDITS)
                        .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                        .where(MEDIA_CREDITS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(PEOPLE.NAME.likeIgnoreCase(containsPattern, '\\'))
        );
        Condition studioMatch = DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_STUDIOS)
                        .join(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                        .where(MEDIA_STUDIOS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(STUDIOS.NAME.likeIgnoreCase(containsPattern, '\\'))
        );
        Condition tagMatch = DSL.exists(
                DSL.selectOne()
                        .from(TITLE_TAGS)
                        .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                        .where(TITLE_TAGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(TAGS.LABEL.likeIgnoreCase(containsPattern, '\\'))
        );

        Condition anyMatch = titleMatch
                .or(directorMatch)
                .or(peopleMatch)
                .or(studioMatch)
                .or(tagMatch);

        Field<Integer> matchTier = DSL.case_()
                .when(MEDIA_ITEMS.TITLE.equalIgnoreCase(trimmed)
                        .or(MEDIA_ITEMS.ORIGINAL_TITLE.equalIgnoreCase(trimmed)), 0)
                .when(MEDIA_ITEMS.TITLE.likeIgnoreCase(prefixPattern, '\\')
                        .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(prefixPattern, '\\')), 1)
                .when(titleMatch, 2)
                .otherwise(3);

        Result<? extends Record> rows = dsl.select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TMDB_ID,
                        MEDIA_TYPES.CODE,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.ORIGINAL_TITLE,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_ITEMS.IMDB_RATING,
                        MEDIA_ITEMS.TMDB_RATING,
                        MEDIA_ITEMS.APP_RATING_SUM,
                        MEDIA_ITEMS.APP_RATING_COUNT,
                        MEDIA_ITEMS.TMDB_POPULARITY,
                        MEDIA_ITEMS.OVERVIEW
                )
                .from(MEDIA_ITEMS)
                .join(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(anyMatch)
                .and(typeCondition(typeFilter))
                .orderBy(
                        matchTier.asc(),
                        MEDIA_ITEMS.TMDB_POPULARITY.desc().nullsLast(),
                        MEDIA_ITEMS.IMDB_VOTES.desc().nullsLast(),
                        MEDIA_ITEMS.TITLE.asc()
                )
                .limit(limit)
                .fetch();

        List<LocalSearchHit> hits = new ArrayList<>(rows.size());
        for (Record row : rows) {
            hits.add(mapHit(row));
        }
        return List.copyOf(hits);
    }

    private static Condition typeCondition(MediaTypeFilter typeFilter) {
        if (typeFilter == null || typeFilter == MediaTypeFilter.ALL) {
            return DSL.trueCondition();
        }
        return switch (typeFilter) {
            case MOVIE -> MEDIA_TYPES.CODE.in("MOVIE", "TV_MOVIE", "SHORT");
            case SERIES -> MEDIA_TYPES.CODE.in("TV_SERIES", "TV_MINI_SERIES");
            case ALL -> DSL.trueCondition();
        };
    }

    private static LocalSearchHit mapHit(Record row) {
        BigDecimal sum = row.get(MEDIA_ITEMS.APP_RATING_SUM);
        Integer count = row.get(MEDIA_ITEMS.APP_RATING_COUNT);
        BigDecimal appRating = (sum != null && count != null && count > 0)
                ? sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                : null;
        return new LocalSearchHit(
                new MediaId(row.get(MEDIA_ITEMS.ID)),
                row.get(MEDIA_ITEMS.TMDB_ID),
                MediaType.fromLabel(row.get(MEDIA_TYPES.CODE)),
                row.get(MEDIA_ITEMS.TITLE),
                row.get(MEDIA_ITEMS.ORIGINAL_TITLE),
                row.get(MEDIA_ITEMS.RELEASE_YEAR),
                row.get(MEDIA_ITEMS.POSTER_PATH),
                row.get(MEDIA_ITEMS.IMDB_RATING),
                row.get(MEDIA_ITEMS.TMDB_RATING),
                appRating,
                count,
                row.get(MEDIA_ITEMS.TMDB_POPULARITY),
                row.get(MEDIA_ITEMS.OVERVIEW)
        );
    }

    @Override
    public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(UserId ownerId, Collection<MediaId> mediaIds) {
        if (ownerId == null || mediaIds == null || mediaIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawMediaIds = mediaIds.stream().map(MediaId::value).toList();
        Result<? extends Record> rows = dsl.select(WATCHLIST_ITEMS.MEDIA_ID, WATCHLISTS.ID)
                .from(WATCHLIST_ITEMS)
                .join(WATCHLISTS).on(WATCHLISTS.ID.eq(WATCHLIST_ITEMS.WATCHLIST_ID))
                .where(WATCHLISTS.OWNER_USER_ID.eq(ownerId.value()))
                .and(WATCHLISTS.DELETED_AT.isNull())
                .and(WATCHLISTS.IS_OFFICIAL.isFalse())
                .and(WATCHLIST_ITEMS.MEDIA_ID.in(rawMediaIds))
                .orderBy(WATCHLISTS.NAME.asc())
                .fetch();

        Map<MediaId, List<WatchlistId>> result = new HashMap<>();
        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(WATCHLIST_ITEMS.MEDIA_ID));
            WatchlistId watchlistId = new WatchlistId(row.get(WATCHLISTS.ID));
            result.computeIfAbsent(mediaId, ignored -> new ArrayList<>()).add(watchlistId);
        }
        return result;
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
