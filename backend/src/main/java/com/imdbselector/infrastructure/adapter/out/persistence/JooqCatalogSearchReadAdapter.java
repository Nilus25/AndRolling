package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.jooq.CommonTableExpression;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record;
import org.jooq.Record2;
import org.jooq.Result;
import org.jooq.SelectConditionStep;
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

import static com.imdbselector.infrastructure.jooq.Tables.FRIENDSHIPS;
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
import static com.imdbselector.infrastructure.jooq.Tables.USER_MEDIA_RATINGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_DIRECT_SHARES;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqCatalogSearchReadAdapter implements CatalogSearchReadPort {
    private static final Pattern FIELD_QUERY_PATTERN = Pattern.compile("^([a-zA-Z_]+):\\s*(.+)$");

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
        boolean shortQuery = trimmed.length() <= 3;
        String escapedLike = escapeLike(trimmed);
        String containsPattern = "%" + escapedLike + "%";
        String prefixPattern = escapedLike + "%";
        String escapedRegex = escapeRegex(trimmed);
        String titleStartsWordRegex = "^" + escapedRegex + "\\M";
        String titleWordBoundaryRegex = "\\m" + escapedRegex + "\\M";
        String wordStartRegex = "\\m" + escapedRegex;

        Condition titleMatch = MEDIA_ITEMS.TITLE.likeIgnoreCase(containsPattern, '\\')
                .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(containsPattern, '\\'));
        Condition titleStartsWordMatch = DSL.condition("{0} ~* {1}", MEDIA_ITEMS.TITLE, DSL.val(titleStartsWordRegex))
                .or(DSL.condition("{0} ~* {1}", MEDIA_ITEMS.ORIGINAL_TITLE, DSL.val(titleStartsWordRegex)));
        Condition titleWordBoundaryMatch = DSL.condition("{0} ~* {1}", MEDIA_ITEMS.TITLE, DSL.val(titleWordBoundaryRegex))
                .or(DSL.condition("{0} ~* {1}", MEDIA_ITEMS.ORIGINAL_TITLE, DSL.val(titleWordBoundaryRegex)));
        Condition titlePrefixMatch = MEDIA_ITEMS.TITLE.likeIgnoreCase(prefixPattern, '\\')
                .or(MEDIA_ITEMS.ORIGINAL_TITLE.likeIgnoreCase(prefixPattern, '\\'));

        Field<Integer> titleTier = DSL.case_()
                .when(MEDIA_ITEMS.TITLE.equalIgnoreCase(trimmed)
                        .or(MEDIA_ITEMS.ORIGINAL_TITLE.equalIgnoreCase(trimmed)), 0)
                .when(titleStartsWordMatch, 1)
                .when(titleWordBoundaryMatch, 2)
                .when(titlePrefixMatch, 3)
                .otherwise(5);

        Condition directorMatch = shortQuery
                ? DSL.condition("{0} ~* {1}", MEDIA_ITEMS.DIRECTOR, DSL.val(wordStartRegex))
                : MEDIA_ITEMS.DIRECTOR.likeIgnoreCase(containsPattern, '\\');
        Condition peopleMatch = shortQuery
                ? DSL.condition("{0} ~* {1}", PEOPLE.NAME, DSL.val(wordStartRegex))
                : PEOPLE.NAME.likeIgnoreCase(containsPattern, '\\');
        Condition studioMatch = shortQuery
                ? DSL.condition("{0} ~* {1}", STUDIOS.NAME, DSL.val(wordStartRegex))
                : STUDIOS.NAME.likeIgnoreCase(containsPattern, '\\');
        Condition tagMatch = shortQuery
                ? DSL.condition("{0} ~* {1}", TAGS.LABEL, DSL.val(wordStartRegex))
                : TAGS.LABEL.likeIgnoreCase(containsPattern, '\\');

        SelectConditionStep<Record2<UUID, Integer>> titleBranch = dsl
                .select(MEDIA_ITEMS.ID.as("media_id"), titleTier.as("tier"))
                .from(MEDIA_ITEMS)
                .where(titleMatch);
        SelectConditionStep<Record2<UUID, Integer>> collectionBranch = dsl
                .select(MEDIA_ITEMS.ID.as("media_id"), DSL.inline(4).as("tier"))
                .from(MEDIA_ITEMS)
                .join(MEDIA_COLLECTIONS).on(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID.eq(MEDIA_ITEMS.TMDB_COLLECTION_ID))
                .where(MEDIA_COLLECTIONS.NAME.likeIgnoreCase(containsPattern, '\\'));
        SelectConditionStep<Record2<UUID, Integer>> overviewBranch = dsl
                .select(MEDIA_ITEMS.ID.as("media_id"), DSL.inline(4).as("tier"))
                .from(MEDIA_ITEMS)
                .where(overviewFtsCondition(trimmed));
        SelectConditionStep<Record2<UUID, Integer>> directorBranch = dsl
                .select(MEDIA_ITEMS.ID.as("media_id"), DSL.inline(6).as("tier"))
                .from(MEDIA_ITEMS)
                .where(directorMatch);
        Field<Integer> peopleTier = DSL.when(MEDIA_CREDITS.ROLE.eq("CREATOR"), 6).otherwise(7);
        SelectConditionStep<Record2<UUID, Integer>> peopleBranch = dsl
                .select(MEDIA_CREDITS.MEDIA_ID.as("media_id"), peopleTier.as("tier"))
                .from(MEDIA_CREDITS)
                .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                .where(peopleMatch);
        SelectConditionStep<Record2<UUID, Integer>> studioBranch = dsl
                .select(MEDIA_STUDIOS.MEDIA_ID.as("media_id"), DSL.inline(7).as("tier"))
                .from(MEDIA_STUDIOS)
                .join(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                .where(studioMatch);
        SelectConditionStep<Record2<UUID, Integer>> tagBranch = dsl
                .select(TITLE_TAGS.MEDIA_ID.as("media_id"), DSL.inline(7).as("tier"))
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .where(tagMatch)
                .and(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.ge(0));

        CommonTableExpression<Record2<UUID, Integer>> candidatesCte = DSL.name("candidates")
                .fields("media_id", "tier")
                .as(titleBranch
                        .unionAll(collectionBranch)
                        .unionAll(overviewBranch)
                        .unionAll(directorBranch)
                        .unionAll(peopleBranch)
                        .unionAll(studioBranch)
                        .unionAll(tagBranch));
        Field<UUID> candMediaId = candidatesCte.field("media_id", UUID.class);
        Field<Integer> candTier = candidatesCte.field("tier", Integer.class);

        CommonTableExpression<Record2<UUID, Integer>> rankedCte = DSL.name("ranked")
                .fields("media_id", "best_tier")
                .as(dsl.select(candMediaId, DSL.min(candTier).as("best_tier"))
                        .from(candidatesCte)
                        .groupBy(candMediaId));
        Field<UUID> rankedMediaId = rankedCte.field("media_id", UUID.class);
        Field<Integer> bestTierField = rankedCte.field("best_tier", Integer.class);

        Result<? extends Record> rows = dsl.with(candidatesCte)
                .with(rankedCte)
                .select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TMDB_ID,
                        MEDIA_TYPES.CODE,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.ORIGINAL_TITLE,
                        MEDIA_ITEMS.DIRECTOR,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.RUNTIME_MINS,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_ITEMS.IMDB_RATING,
                        MEDIA_ITEMS.TMDB_RATING,
                        MEDIA_ITEMS.APP_RATING_SUM,
                        MEDIA_ITEMS.APP_RATING_COUNT,
                        MEDIA_ITEMS.TMDB_POPULARITY,
                        MEDIA_ITEMS.OVERVIEW,
                        bestTierField
                )
                .from(rankedCte)
                .join(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(rankedMediaId))
                .join(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(typeCondition(typeFilter))
                .and(filterCondition)
                .orderBy(
                        bestTierField.asc(),
                        DSL.coalesce(MEDIA_ITEMS.TMDB_POPULARITY, BigDecimal.ZERO).desc(),
                        DSL.coalesce(MEDIA_ITEMS.IMDB_VOTES, 0).desc(),
                        MEDIA_ITEMS.TITLE.asc()
                )
                .limit(limit + 1)
                .offset(offset)
                .fetch();

        if (rows.isEmpty() && offset == 0 && trimmed.length() >= 4) {
            return searchLocalCatalogFuzzy(trimmed, typeFilter, filterCondition, limit);
        }

        boolean hasMore = rows.size() > limit;
        int take = Math.min(rows.size(), limit);
        List<LocalSearchHit> hits = mapHits(rows, take, bestTierField);
        return new LocalBrowsePage(hits, hasMore);
    }

    private LocalBrowsePage searchLocalCatalogFuzzy(
            String trimmed,
            MediaTypeFilter typeFilter,
            Condition filterCondition,
            int limit
    ) {
        Field<String> queryVal = DSL.val(trimmed);
        SelectConditionStep<Record2<UUID, Double>> titleFuzzy = dsl
                .select(
                        MEDIA_ITEMS.ID.as("media_id"),
                        fuzzyScoreField(queryVal, MEDIA_ITEMS.TITLE, 0.12).as("sim")
                )
                .from(MEDIA_ITEMS)
                .where(DSL.condition("{0} <% {1}", queryVal, MEDIA_ITEMS.TITLE));
        SelectConditionStep<Record2<UUID, Double>> originalTitleFuzzy = dsl
                .select(
                        MEDIA_ITEMS.ID.as("media_id"),
                        fuzzyScoreField(queryVal, MEDIA_ITEMS.ORIGINAL_TITLE, 0.12).as("sim")
                )
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.ORIGINAL_TITLE.isNotNull())
                .and(DSL.condition("{0} <% {1}", queryVal, MEDIA_ITEMS.ORIGINAL_TITLE));
        SelectConditionStep<Record2<UUID, Double>> directorFuzzy = dsl
                .select(
                        MEDIA_ITEMS.ID.as("media_id"),
                        fuzzyScoreField(queryVal, MEDIA_ITEMS.DIRECTOR, 0.08).as("sim")
                )
                .from(MEDIA_ITEMS)
                .where(DSL.condition("{0} <% {1}", queryVal, MEDIA_ITEMS.DIRECTOR));
        Field<Double> peopleBonus = DSL.when(MEDIA_CREDITS.ROLE.eq("CREATOR"), 0.08).otherwise(0.0);
        SelectConditionStep<Record2<UUID, Double>> peopleFuzzy = dsl
                .select(
                        MEDIA_CREDITS.MEDIA_ID.as("media_id"),
                        fuzzyScoreField(queryVal, PEOPLE.NAME, peopleBonus).as("sim")
                )
                .from(MEDIA_CREDITS)
                .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                .where(DSL.condition("{0} <% {1}", queryVal, PEOPLE.NAME));
        SelectConditionStep<Record2<UUID, Double>> collectionFuzzy = dsl
                .select(
                        MEDIA_ITEMS.ID.as("media_id"),
                        fuzzyScoreField(queryVal, MEDIA_COLLECTIONS.NAME, 0.06).as("sim")
                )
                .from(MEDIA_ITEMS)
                .join(MEDIA_COLLECTIONS).on(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID.eq(MEDIA_ITEMS.TMDB_COLLECTION_ID))
                .where(DSL.condition("{0} <% {1}", queryVal, MEDIA_COLLECTIONS.NAME));

        CommonTableExpression<Record2<UUID, Double>> fuzzyCandidates = DSL.name("fuzzy_candidates")
                .fields("media_id", "sim")
                .as(titleFuzzy
                        .unionAll(originalTitleFuzzy)
                        .unionAll(directorFuzzy)
                        .unionAll(peopleFuzzy)
                        .unionAll(collectionFuzzy));
        Field<UUID> candMediaId = fuzzyCandidates.field("media_id", UUID.class);
        Field<Double> candSim = fuzzyCandidates.field("sim", Double.class);

        CommonTableExpression<Record2<UUID, Double>> fuzzyRanked = DSL.name("fuzzy_ranked")
                .fields("media_id", "best_sim")
                .as(dsl.select(candMediaId, DSL.max(candSim).as("best_sim"))
                        .from(fuzzyCandidates)
                        .groupBy(candMediaId));
        Field<UUID> rankedMediaId = fuzzyRanked.field("media_id", UUID.class);
        Field<Double> bestSimField = fuzzyRanked.field("best_sim", Double.class);
        Field<Integer> fuzzyTierField = DSL.inline(7).as("best_tier");

        Result<? extends Record> rows = dsl.with(fuzzyCandidates)
                .with(fuzzyRanked)
                .select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.TMDB_ID,
                        MEDIA_TYPES.CODE,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.ORIGINAL_TITLE,
                        MEDIA_ITEMS.DIRECTOR,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.RUNTIME_MINS,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_ITEMS.IMDB_RATING,
                        MEDIA_ITEMS.TMDB_RATING,
                        MEDIA_ITEMS.APP_RATING_SUM,
                        MEDIA_ITEMS.APP_RATING_COUNT,
                        MEDIA_ITEMS.TMDB_POPULARITY,
                        MEDIA_ITEMS.OVERVIEW,
                        fuzzyTierField
                )
                .from(fuzzyRanked)
                .join(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(rankedMediaId))
                .join(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(typeCondition(typeFilter))
                .and(filterCondition)
                .orderBy(
                        bestSimField.desc(),
                        DSL.coalesce(MEDIA_ITEMS.TMDB_POPULARITY, BigDecimal.ZERO).desc(),
                        DSL.coalesce(MEDIA_ITEMS.IMDB_VOTES, 0).desc(),
                        MEDIA_ITEMS.TITLE.asc()
                )
                .limit(limit)
                .fetch();

        List<LocalSearchHit> hits = mapHits(rows, rows.size(), fuzzyTierField);
        return new LocalBrowsePage(hits, false);
    }

    private static Field<Double> fuzzyScoreField(Field<String> queryVal, Field<String> targetCol, double bonus) {
        return fuzzyScoreField(queryVal, targetCol, DSL.inline(bonus));
    }

    private static Field<Double> fuzzyScoreField(Field<String> queryVal, Field<String> targetCol, Field<Double> bonus) {
        return DSL.field(
                "(0.5 * word_similarity({0}, {1}) + 0.5 * similarity({0}, {1}) + {2})",
                Double.class,
                queryVal,
                targetCol,
                bonus
        );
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
                        MEDIA_ITEMS.DIRECTOR,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.RUNTIME_MINS,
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
        return new LocalBrowsePage(mapHits(rows, take, null), hasMore);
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
            case "tag", "tags" -> new FieldSearchQuery(
                    DSL.exists(
                            DSL.selectOne()
                                    .from(TITLE_TAGS)
                                    .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                                    .where(TITLE_TAGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                    .and(TAGS.BLOCKED.isFalse())
                                    .and(TITLE_TAGS.VOTE_SCORE.ge(0))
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
                    personRoleCondition(containsPattern, MediaCreditRoles.ACTOR_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "director" -> new FieldSearchQuery(
                    MEDIA_ITEMS.DIRECTOR.likeIgnoreCase(containsPattern, '\\')
                            .or(personRoleCondition(containsPattern, MediaCreditRoles.DIRECTOR_ROLES)),
                    FieldSearchSort.POPULARITY
            );
            case "writer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, MediaCreditRoles.WRITER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "composer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, MediaCreditRoles.COMPOSER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "cinematographer" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, MediaCreditRoles.CINEMATOGRAPHER_ROLES),
                    FieldSearchSort.POPULARITY
            );
            case "creator" -> new FieldSearchQuery(
                    personRoleCondition(containsPattern, MediaCreditRoles.CREATOR_ROLES),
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
                : MEDIA_CREDITS.ROLE.in(roles);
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
                filterContext.effectiveSubscriptions(),
                filterContext.resolvedListTargets()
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

    private List<LocalSearchHit> mapHits(Result<? extends Record> rows, int take, Field<Integer> tierField) {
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
            Integer matchTier = tierField == null ? null : row.get(tierField);
            hits.add(mapHit(row, genres, matchTier));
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

    private static LocalSearchHit mapHit(Record row, List<String> genres, Integer matchTier) {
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
                row.get(MEDIA_ITEMS.DIRECTOR),
                row.get(MEDIA_ITEMS.RELEASE_YEAR),
                row.get(MEDIA_ITEMS.RUNTIME_MINS),
                row.get(MEDIA_ITEMS.POSTER_PATH),
                row.get(MEDIA_ITEMS.IMDB_RATING),
                row.get(MEDIA_ITEMS.TMDB_RATING),
                appRating,
                count,
                row.get(MEDIA_ITEMS.TMDB_POPULARITY),
                row.get(MEDIA_ITEMS.OVERVIEW),
                List.copyOf(genres),
                matchTier
        );
    }

    @Override
    public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(UserId ownerId, Collection<MediaId> mediaIds) {
        if (ownerId == null || mediaIds == null || mediaIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawMediaIds = mediaIds.stream().map(MediaId::value).toList();
        UUID actorRawId = ownerId.value();
        Condition isOwner = WATCHLISTS.OWNER_USER_ID.eq(actorRawId);
        Condition isAcceptedFriendEditor = DSL.exists(
                dsl.selectOne()
                        .from(WATCHLIST_DIRECT_SHARES)
                        .join(FRIENDSHIPS).on(
                                FRIENDSHIPS.STATUS.eq("ACCEPTED")
                                        .and(
                                                FRIENDSHIPS.USER_LOW_ID.eq(WATCHLISTS.OWNER_USER_ID)
                                                        .and(FRIENDSHIPS.USER_HIGH_ID.eq(actorRawId))
                                                        .or(FRIENDSHIPS.USER_LOW_ID.eq(actorRawId)
                                                                .and(FRIENDSHIPS.USER_HIGH_ID.eq(WATCHLISTS.OWNER_USER_ID)))
                                        )
                        )
                        .where(WATCHLIST_DIRECT_SHARES.WATCHLIST_ID.eq(WATCHLISTS.ID))
                        .and(WATCHLIST_DIRECT_SHARES.RECIPIENT_USER_ID.eq(actorRawId))
                        .and(WATCHLIST_DIRECT_SHARES.ROLE.eq("EDITOR"))
        );
        Result<? extends Record> rows = dsl.select(WATCHLIST_ITEMS.MEDIA_ID, WATCHLISTS.ID)
                .from(WATCHLIST_ITEMS)
                .join(WATCHLISTS).on(WATCHLISTS.ID.eq(WATCHLIST_ITEMS.WATCHLIST_ID))
                .where(WATCHLISTS.DELETED_AT.isNull())
                .and(WATCHLISTS.IS_OFFICIAL.isFalse())
                .and(WATCHLISTS.LIVE_OPERATOR.isNull())
                .and(WATCHLIST_ITEMS.MEDIA_ID.in(rawMediaIds))
                .and(isOwner.or(isAcceptedFriendEditor))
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

    @Override
    public Map<MediaId, BigDecimal> findUserRatings(UserId userId, Collection<MediaId> mediaIds) {
        if (userId == null || mediaIds == null || mediaIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawMediaIds = mediaIds.stream().map(MediaId::value).toList();
        Result<? extends Record> rows = dsl.select(USER_MEDIA_RATINGS.MEDIA_ID, USER_MEDIA_RATINGS.RATING)
                .from(USER_MEDIA_RATINGS)
                .where(USER_MEDIA_RATINGS.USER_ID.eq(userId.value()))
                .and(USER_MEDIA_RATINGS.MEDIA_ID.in(rawMediaIds))
                .and(USER_MEDIA_RATINGS.RATING.isNotNull())
                .fetch();

        Map<MediaId, BigDecimal> result = new HashMap<>();
        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(USER_MEDIA_RATINGS.MEDIA_ID));
            BigDecimal rating = row.get(USER_MEDIA_RATINGS.RATING);
            if (rating != null) {
                result.put(mediaId, rating);
            }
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
