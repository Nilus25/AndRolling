package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_COLLECTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqCatalogSearchReadAdapter implements CatalogSearchReadPort {
    private static final Pattern FIELD_QUERY_PATTERN = Pattern.compile("^([a-zA-Z_]+):\\s*(.+)$");
    private static final List<String> ACTOR_ROLES = List.of("ACTOR", "CAST");
    private static final List<String> DIRECTOR_ROLES = List.of("DIRECTOR");
    private static final List<String> WRITER_ROLES = List.of("WRITER");
    private static final List<String> COMPOSER_ROLES = List.of("COMPOSER", "ORIGINAL_MUSIC_COMPOSER");
    private static final List<String> CINEMATOGRAPHER_ROLES = List.of("CINEMATOGRAPHER", "DIRECTOR_OF_PHOTOGRAPHY");
    private static final List<String> CREATOR_ROLES = List.of("CREATOR");

    private enum FieldSearchSort {
        POPULARITY,
        FRANCHISE_ORDER
    }

    private record FieldSearchQuery(Condition condition, FieldSearchSort sort) {
    }

    private final DSLContext dsl;

    public JooqCatalogSearchReadAdapter(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
        return browseLocalCatalog(typeFilter, null, offset, limit);
    }

    @Override
    public LocalBrowsePage browseLocalCatalog(
            MediaTypeFilter typeFilter,
            CatalogFilterContext filterContext,
            int offset,
            int limit
    ) {
        if (limit <= 0 || offset < 0) {
            return new LocalBrowsePage(List.of(), false);
        }
        Condition filterCondition = filterCondition(filterContext);
        return fetchPopularityPage(typeCondition(typeFilter).and(filterCondition), offset, limit);
    }

    @Override
    public LocalBrowsePage searchLocalCatalog(String query, MediaTypeFilter typeFilter, int offset, int limit) {
        return searchLocalCatalog(query, typeFilter, null, offset, limit);
    }

    @Override
    public LocalBrowsePage searchLocalCatalog(
            String query,
            MediaTypeFilter typeFilter,
            CatalogFilterContext filterContext,
            int offset,
            int limit
    ) {
        if (query == null || query.isBlank() || limit <= 0 || offset < 0) {
            return new LocalBrowsePage(List.of(), false);
        }
        Condition filterCondition = filterCondition(filterContext);
        String trimmed = query.trim();
        FieldSearchQuery fieldQuery = fieldSearchQuery(trimmed);
        if (fieldQuery != null) {
            Condition combined = fieldQuery.condition().and(typeCondition(typeFilter)).and(filterCondition);
            if (fieldQuery.sort() == FieldSearchSort.FRANCHISE_ORDER) {
                return fetchFranchiseOrderedPage(combined, offset, limit);
            }
            return fetchPopularityPage(combined, offset, limit);
        }
        String containsPattern = "%" + escapeLike(trimmed) + "%";
        String prefixPattern = escapeLike(trimmed) + "%";
        String wordPattern = "\\m" + escapeRegex(trimmed) + "\\M";

        Condition titleMatch = MEDIA_ITEMS.TITLE.likeIgnoreCase(containsPattern, '\\')
                .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(containsPattern, '\\'));
        Condition wordBoundaryMatch = DSL.condition("{0} ~* {1}", MEDIA_ITEMS.TITLE, DSL.val(wordPattern))
                .or(DSL.condition("{0} ~* {1}", MEDIA_ITEMS.ORIGINAL_TITLE, DSL.val(wordPattern)));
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
        Condition collectionMatch = MEDIA_ITEMS.TMDB_COLLECTION_ID.isNotNull()
                .and(DSL.exists(
                        DSL.selectOne()
                                .from(MEDIA_COLLECTIONS)
                                .where(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID.eq(MEDIA_ITEMS.TMDB_COLLECTION_ID))
                                .and(MEDIA_COLLECTIONS.NAME.likeIgnoreCase(containsPattern, '\\'))
                ));
        Condition overviewMatch = overviewFtsCondition(trimmed);

        Condition anyMatch = titleMatch
                .or(collectionMatch)
                .or(directorMatch)
                .or(peopleMatch)
                .or(studioMatch)
                .or(tagMatch)
                .or(overviewMatch);

        Field<Integer> matchTier = DSL.case_()
                .when(MEDIA_ITEMS.TITLE.equalIgnoreCase(trimmed)
                        .or(MEDIA_ITEMS.ORIGINAL_TITLE.equalIgnoreCase(trimmed)), 0)
                .when(MEDIA_ITEMS.TITLE.likeIgnoreCase(prefixPattern, '\\')
                        .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(prefixPattern, '\\')), 1)
                .when(wordBoundaryMatch, 2)
                .when(collectionMatch, 3)
                .when(titleMatch, 4)
                .when(directorMatch.or(peopleMatch).or(studioMatch).or(tagMatch), 5)
                .otherwise(6);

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
                .and(filterCondition)
                .orderBy(
                        matchTier.asc(),
                        DSL.coalesce(MEDIA_ITEMS.TMDB_POPULARITY, BigDecimal.ZERO).desc(),
                        DSL.coalesce(MEDIA_ITEMS.IMDB_VOTES, 0).desc(),
                        MEDIA_ITEMS.TITLE.asc()
                )
                .limit(limit + 1)
                .offset(offset)
                .fetch();

        boolean hasMore = rows.size() > limit;
        int take = Math.min(rows.size(), limit);
        List<LocalSearchHit> hits = mapHits(rows, take);
        return new LocalBrowsePage(hits, hasMore);
    }

    @Override
    public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
        return searchLocalCatalog(query, typeFilter, 0, limit).hits();
    }

    private LocalBrowsePage fetchPopularityPage(Condition whereCondition, int offset, int limit) {
        return fetchPage(
                whereCondition,
                offset,
                limit,
                DSL.coalesce(MEDIA_ITEMS.TMDB_POPULARITY, BigDecimal.ZERO).desc(),
                DSL.coalesce(MEDIA_ITEMS.IMDB_VOTES, 0).desc(),
                MEDIA_ITEMS.ID.asc()
        );
    }

    private LocalBrowsePage fetchFranchiseOrderedPage(Condition whereCondition, int offset, int limit) {
        return fetchPage(
                whereCondition,
                offset,
                limit,
                MEDIA_ITEMS.TMDB_COLLECTION_ID.asc().nullsLast(),
                MEDIA_ITEMS.COLLECTION_POSITION.asc().nullsLast(),
                MEDIA_ITEMS.RELEASE_YEAR.asc().nullsLast(),
                MEDIA_ITEMS.TITLE.asc(),
                MEDIA_ITEMS.ID.asc()
        );
    }

    private LocalBrowsePage fetchPage(
            Condition whereCondition,
            int offset,
            int limit,
            OrderField<?>... orderFields
    ) {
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
                .where(whereCondition)
                .orderBy(orderFields)
                .limit(limit + 1)
                .offset(offset)
                .fetch();

        boolean hasMore = rows.size() > limit;
        int take = Math.min(rows.size(), limit);
        return new LocalBrowsePage(mapHits(rows, take), hasMore);
    }

    private static Condition overviewFtsCondition(String text) {
        return MEDIA_ITEMS.OVERVIEW.isNotNull()
                .and(DSL.condition(
                        "to_tsvector('english', coalesce({0}, '')) @@ websearch_to_tsquery('english', {1})",
                        MEDIA_ITEMS.OVERVIEW,
                        DSL.val(text)
                ));
    }

    private static FieldSearchQuery fieldSearchQuery(String trimmed) {
        Matcher matcher = FIELD_QUERY_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return null;
        }
        String field = matcher.group(1).toLowerCase(Locale.ROOT);
        String rawValue = stripQuotes(matcher.group(2).trim());
        if (rawValue.isBlank()) {
            return null;
        }
        String containsPattern = "%" + escapeLike(rawValue) + "%";
        return switch (field) {
            case "tag" -> new FieldSearchQuery(
                    DSL.exists(
                            DSL.selectOne()
                                    .from(TITLE_TAGS)
                                    .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                                    .where(TITLE_TAGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                    .and(TAGS.SLUG.equalIgnoreCase(rawValue).or(TAGS.LABEL.equalIgnoreCase(rawValue)))
                    ),
                    FieldSearchSort.POPULARITY
            );
            case "genre" -> new FieldSearchQuery(
                    DSL.exists(
                            DSL.selectOne()
                                    .from(MEDIA_ITEM_GENRES)
                                    .join(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                                    .where(MEDIA_ITEM_GENRES.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                    .and(GENRES.CODE.equalIgnoreCase(rawValue).or(GENRES.LABEL.equalIgnoreCase(rawValue)))
                    ),
                    FieldSearchSort.POPULARITY
            );
            case "person" -> new FieldSearchQuery(
                    MEDIA_ITEMS.DIRECTOR.likeIgnoreCase(containsPattern, '\\')
                            .or(personRoleCondition(containsPattern, null)),
                    FieldSearchSort.POPULARITY
            );
            case "actor", "cast" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, ACTOR_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "director" -> new FieldSearchQuery(
                    MEDIA_ITEMS.DIRECTOR.likeIgnoreCase(containsPattern, '\\')
                            .or(personRoleCondition(containsPattern, DIRECTOR_ROLES)),
                    FieldSearchSort.POPULARITY
            );
            case "writer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, WRITER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "composer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, COMPOSER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "cinematographer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, CINEMATOGRAPHER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "creator" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, CREATOR_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "studio", "network" -> new FieldSearchQuery(
                    DSL.exists(
                            DSL.selectOne()
                                    .from(MEDIA_STUDIOS)
                                    .join(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                                    .where(MEDIA_STUDIOS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                    .and(STUDIOS.NAME.likeIgnoreCase(containsPattern, '\\'))
                    ),
                    FieldSearchSort.POPULARITY
            );
            case "collection", "franchise" -> new FieldSearchQuery(
                    MEDIA_ITEMS.TMDB_COLLECTION_ID.isNotNull()
                            .and(DSL.exists(
                                    DSL.selectOne()
                                            .from(MEDIA_COLLECTIONS)
                                            .where(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID.eq(MEDIA_ITEMS.TMDB_COLLECTION_ID))
                                            .and(MEDIA_COLLECTIONS.NAME.likeIgnoreCase(containsPattern, '\\'))
                            )),
                    FieldSearchSort.FRANCHISE_ORDER
            );
            case "country" -> new FieldSearchQuery(
                    MEDIA_ITEMS.ORIGIN_COUNTRY.isNotNull()
                            .and(DSL.trim(MEDIA_ITEMS.ORIGIN_COUNTRY).ne(""))
                            .and(DSL.exists(
                                    DSL.selectOne()
                                            .from(DSL.table(
                                                    "unnest(string_to_array({0}, ',')) AS tok(val)",
                                                    MEDIA_ITEMS.ORIGIN_COUNTRY
                                            ))
                                            .where(DSL.upper(DSL.trim(DSL.field("tok.val", String.class)))
                                                    .eq(rawValue.toUpperCase(Locale.ROOT)))
                            )),
                    FieldSearchSort.POPULARITY
            );
            case "lang", "language" -> new FieldSearchQuery(
                    MEDIA_ITEMS.ORIGINAL_LANGUAGE.isNotNull()
                            .and(DSL.lower(DSL.trim(MEDIA_ITEMS.ORIGINAL_LANGUAGE))
                                    .eq(rawValue.toLowerCase(Locale.ROOT))),
                    FieldSearchSort.POPULARITY
            );
            case "plot", "synopsis" -> new FieldSearchQuery(
                    overviewFtsCondition(rawValue),
                    FieldSearchSort.POPULARITY
            );
            default -> null;
        };
    }

    private static Condition personRoleCondition(String containsPattern, List<String> roles) {
        Condition roleCondition = roles == null
                ? DSL.trueCondition()
                : DSL.upper(DSL.trim(MEDIA_CREDITS.ROLE)).in(roles);
        return DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_CREDITS)
                        .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                        .where(MEDIA_CREDITS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(roleCondition)
                        .and(PEOPLE.NAME.likeIgnoreCase(containsPattern, '\\'))
        );
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }

    private static Condition filterCondition(CatalogFilterContext filterContext) {
        if (filterContext == null || filterContext.criteria() == null) {
            return DSL.trueCondition();
        }
        ScoreSourcePreference preference = filterContext.scoreSourcePreference() == null
                ? ScoreSourcePreference.OMDB
                : filterContext.scoreSourcePreference();
        return JooqFilterConditionBuilder.buildFilterCondition(
                filterContext.criteria(),
                filterContext.actorId(),
                preference,
                filterContext.effectiveWatchRegion(),
                filterContext.effectiveSubscriptions()
        );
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

    private List<LocalSearchHit> mapHits(Result<? extends Record> rows, int take) {
        if (take <= 0 || rows.isEmpty()) {
            return List.of();
        }
        List<UUID> mediaIds = new ArrayList<>(take);
        for (int i = 0; i < take; i++) {
            mediaIds.add(rows.get(i).get(MEDIA_ITEMS.ID));
        }
        Map<UUID, List<String>> genresByMediaId = loadGenresByMediaId(mediaIds);
        List<LocalSearchHit> hits = new ArrayList<>(take);
        for (int i = 0; i < take; i++) {
            Record row = rows.get(i);
            List<String> genres = genresByMediaId.getOrDefault(row.get(MEDIA_ITEMS.ID), List.of());
            hits.add(mapHit(row, genres));
        }
        return List.copyOf(hits);
    }

    private Map<UUID, List<String>> loadGenresByMediaId(Collection<UUID> mediaIds) {
        if (mediaIds.isEmpty()) {
            return Map.of();
        }
        Result<? extends Record> rows = dsl.select(MEDIA_ITEM_GENRES.MEDIA_ID, GENRES.LABEL)
                .from(MEDIA_ITEM_GENRES)
                .join(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                .where(MEDIA_ITEM_GENRES.MEDIA_ID.in(mediaIds))
                .orderBy(GENRES.LABEL.asc())
                .fetch();
        Map<UUID, List<String>> result = new HashMap<>();
        for (Record row : rows) {
            UUID mediaId = row.get(MEDIA_ITEM_GENRES.MEDIA_ID);
            String label = row.get(GENRES.LABEL);
            if (label != null && !label.isBlank()) {
                result.computeIfAbsent(mediaId, ignored -> new ArrayList<>()).add(label);
            }
        }
        return result;
    }

    private static LocalSearchHit mapHit(Record row, List<String> genres) {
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
                row.get(MEDIA_ITEMS.OVERVIEW),
                List.copyOf(genres)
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

    private static String escapeRegex(String raw) {
        StringBuilder sb = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ("\\.*+?[](){}^$|".indexOf(c) >= 0) {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
