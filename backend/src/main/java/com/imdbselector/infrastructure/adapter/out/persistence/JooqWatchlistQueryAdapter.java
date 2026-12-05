package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import org.jooq.CommonTableExpression;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.SelectFieldOrAsterisk;
import org.jooq.SortField;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.USER_MEDIA_RATINGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_REVIEWS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqWatchlistQueryAdapter implements WatchlistQueryReadPort {
    private static final List<String> COMMON_CERTIFICATIONS = List.of(
            "G", "PG", "PG-13", "R", "NC-17",
            "TV-Y", "TV-Y7", "TV-G", "TV-PG", "TV-14", "TV-MA"
    );

    private final DSLContext dsl;
    private final MediaFilterLookupPort mediaFilterLookupPort;

    public JooqWatchlistQueryAdapter(DSLContext dsl, MediaFilterLookupPort mediaFilterLookupPort) {
        this.dsl = Objects.requireNonNull(dsl);
        this.mediaFilterLookupPort = mediaFilterLookupPort;
    }

    @Override
    public PagedWatchlistItems queryPage(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            SortBy sortBy,
            SortDirection sortDirection,
            ScoreSourcePreference scoreSourcePreference,
            int page,
            int size
    ) {
        FilterCriteria effectiveCriteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        ScoreSourcePreference effectivePreference = scoreSourcePreference == null
                ? ScoreSourcePreference.OMDB
                : scoreSourcePreference;

        Condition seenCondition = actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name()))
                );
        Condition inProgressCondition = actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.IN_PROGRESS.name()))
                );
        Condition ratedCondition = actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_MEDIA_RATINGS)
                                .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                );

        Condition whereCondition = buildTargetCondition(target, actorId)
                .and(buildFilterCondition(
                        effectiveCriteria,
                        actorId,
                        effectivePreference,
                        effectiveWatchRegion,
                        effectiveSubscriptions,
                        seenCondition,
                        inProgressCondition,
                        ratedCondition
                ));

        Field<BigDecimal> effectiveRating = JooqQueryExpressionCompiler.effectiveRatingField(effectivePreference);
        Field<Boolean> isSeenExpr = actorId == null
                ? DSL.inline(false)
                : DSL.when(seenCondition, true).otherwise(false);
        Field<Boolean> isInProgressExpr = actorId == null
                ? DSL.inline(false)
                : DSL.when(inProgressCondition, true).otherwise(false);

        CommonTableExpression<?> filteredCte = DSL.name("filtered").as(
                DSL.select(
                        MEDIA_ITEMS.ID.as("id"),
                        effectiveRating.as("eff_rating"),
                        isSeenExpr.as("is_seen"),
                        isInProgressExpr.as("is_in_progress")
                )
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(whereCondition)
        );

        Field<UUID> filteredId = DSL.field(DSL.name("filtered", "id"), UUID.class);
        Field<BigDecimal> filteredEffRating = DSL.field(DSL.name("filtered", "eff_rating"), BigDecimal.class);
        Field<Boolean> filteredIsSeen = DSL.field(DSL.name("filtered", "is_seen"), Boolean.class);
        Field<Boolean> filteredIsInProgress = DSL.field(DSL.name("filtered", "is_in_progress"), Boolean.class);

        CommonTableExpression<?> statsCte = DSL.name("stats").as(
                DSL.select(
                        DSL.count().as("total_count"),
                        DSL.count().filterWhere(filteredIsSeen.isFalse()).as("unseen_count"),
                        DSL.sum(filteredEffRating).as("rating_sum"),
                        DSL.count(filteredEffRating).as("rated_count")
                )
                .from(DSL.table(DSL.name("filtered")))
        );

        Field<Integer> genreCountField = DSL.count().as("genre_count");
        CommonTableExpression<?> topGenreCte = DSL.name("top_genre").as(
                DSL.select(GENRES.LABEL.as("top_genre"))
                        .from(DSL.table(DSL.name("filtered")))
                        .innerJoin(MEDIA_ITEM_GENRES).on(MEDIA_ITEM_GENRES.MEDIA_ID.eq(filteredId))
                        .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                        .groupBy(GENRES.LABEL)
                        .orderBy(genreCountField.desc(), GENRES.LABEL.asc())
                        .limit(1)
        );

        List<OrderField<?>> orderFields = buildOrderFields(
                sortBy,
                sortDirection,
                effectivePreference,
                actorId,
                filteredIsSeen,
                filteredIsInProgress
        );
        long offset = (long) page * (long) size;
        Field<Integer> rowOrdExpr = DSL.rowNumber().over(DSL.orderBy(orderFields)).as("row_ord");

        CommonTableExpression<?> pagedCte = DSL.name("paged").as(
                DSL.select(
                        filteredId.as("id"),
                        filteredIsSeen.as("is_seen"),
                        filteredIsInProgress.as("is_in_progress"),
                        rowOrdExpr
                )
                .from(DSL.table(DSL.name("filtered")))
                .innerJoin(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(filteredId))
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .orderBy(orderFields)
                .limit(size)
                .offset((int) offset)
        );

        Field<Integer> statsTotalCount = DSL.field(DSL.name("stats", "total_count"), Integer.class);
        Field<Integer> statsUnseenCount = DSL.field(DSL.name("stats", "unseen_count"), Integer.class);
        Field<BigDecimal> statsRatingSum = DSL.field(DSL.name("stats", "rating_sum"), BigDecimal.class);
        Field<Integer> statsRatedCount = DSL.field(DSL.name("stats", "rated_count"), Integer.class);
        Field<String> topGenreField = DSL.field(DSL.name("top_genre", "top_genre"), String.class);
        Field<UUID> pagedId = DSL.field(DSL.name("paged", "id"), UUID.class);
        Field<Boolean> pagedIsSeen = DSL.field(DSL.name("paged", "is_seen"), Boolean.class);
        Field<Boolean> pagedIsInProgress = DSL.field(DSL.name("paged", "is_in_progress"), Boolean.class);
        Field<Integer> pagedRowOrd = DSL.field(DSL.name("paged", "row_ord"), Integer.class);

        Field<String[]> genreCodesField = DSL.field(
                DSL.select(DSL.arrayAgg(GENRES.CODE))
                        .from(MEDIA_ITEM_GENRES)
                        .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                        .where(MEDIA_ITEM_GENRES.MEDIA_ID.eq(pagedId))
        ).as("genre_codes");

        Field<BigDecimal> userRatingField = (actorId == null
                ? DSL.inline((BigDecimal) null, BigDecimal.class)
                : DSL.field(
                        DSL.select(USER_MEDIA_RATINGS.RATING)
                                .from(USER_MEDIA_RATINGS)
                                .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(pagedId))
                                .limit(1)
                )).as("user_rating");

        Field<LocalDate> lastWatchedAtField = (actorId == null
                ? DSL.inline((LocalDate) null, LocalDate.class)
                : DSL.field(
                        DSL.select(DSL.max(USER_REVIEWS.WATCHED_AT))
                                .from(USER_REVIEWS)
                                .where(USER_REVIEWS.USER_ID.eq(actorId.value()))
                                .and(USER_REVIEWS.MEDIA_ID.eq(pagedId))
                )).as("last_watched_at");

        List<SelectFieldOrAsterisk> selectFields = new ArrayList<>();
        selectFields.add(statsTotalCount);
        selectFields.add(statsUnseenCount);
        selectFields.add(statsRatingSum);
        selectFields.add(statsRatedCount);
        selectFields.add(topGenreField);
        selectFields.add(pagedIsSeen);
        selectFields.add(pagedIsInProgress);
        selectFields.add(genreCodesField);
        selectFields.add(userRatingField);
        selectFields.add(lastWatchedAtField);
        for (SelectFieldOrAsterisk itemField : JooqMediaItemRepository.MEDIA_ITEM_SELECT_FIELDS) {
            selectFields.add(itemField);
        }

        Result<Record> rows = dsl.with(filteredCte, statsCte, topGenreCte, pagedCte)
                .select(selectFields)
                .from(DSL.table(DSL.name("stats")))
                .leftJoin(DSL.table(DSL.name("top_genre"))).on(DSL.trueCondition())
                .leftJoin(DSL.table(DSL.name("paged"))).on(DSL.trueCondition())
                .leftJoin(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(pagedId))
                .leftJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .orderBy(pagedRowOrd.asc().nullsLast())
                .fetch();

        if (rows.isEmpty()) {
            return new PagedWatchlistItems(List.of(), page, size, 0, 0, false, 0, null, null);
        }

        Record first = rows.getFirst();
        int totalItems = first.get(statsTotalCount) == null ? 0 : first.get(statsTotalCount);
        int unseenCount = first.get(statsUnseenCount) == null ? 0 : first.get(statsUnseenCount);
        BigDecimal ratingSum = first.get(statsRatingSum);
        int ratedCount = first.get(statsRatedCount) == null ? 0 : first.get(statsRatedCount);
        BigDecimal avgRating = (ratedCount == 0 || ratingSum == null)
                ? null
                : ratingSum.divide(BigDecimal.valueOf(ratedCount), 1, RoundingMode.HALF_UP);
        String topGenre = first.get(topGenreField);
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        boolean hasMore = offset + size < totalItems;

        List<MediaItem> pageItems = new ArrayList<>();
        List<Boolean> seenFlags = new ArrayList<>();
        List<Boolean> inProgressFlags = new ArrayList<>();
        List<BigDecimal> userRatings = new ArrayList<>();
        List<LocalDate> lastWatchedDates = new ArrayList<>();

        for (Record row : rows) {
            if (row.get(MEDIA_ITEMS.ID) == null) {
                continue;
            }
            Set<Genre> genres = parseGenreCodes(row.get(genreCodesField));
            pageItems.add(JooqMediaItemRepository.mapRecord(row, genres));
            seenFlags.add(Boolean.TRUE.equals(row.get(pagedIsSeen)));
            inProgressFlags.add(Boolean.TRUE.equals(row.get(pagedIsInProgress)));
            userRatings.add(row.get(userRatingField));
            lastWatchedDates.add(row.get(lastWatchedAtField));
        }

        Map<MediaId, MediaFilterSignals> offerSignals = Map.of();
        if (!pageItems.isEmpty()
                && mediaFilterLookupPort != null
                && effectiveCriteria.onlyOnMySubscriptions()
                && effectiveSubscriptions != null
                && !effectiveSubscriptions.isEmpty()) {
            Set<MediaId> pageMediaIds = new HashSet<>(pageItems.size());
            for (MediaItem item : pageItems) {
                pageMediaIds.add(item.id());
            }
            offerSignals = mediaFilterLookupPort.loadSignals(
                    pageMediaIds,
                    effectiveWatchRegion,
                    false,
                    false,
                    false,
                    false,
                    effectiveSubscriptions
            );
        }

        List<WatchlistItemView> views = new ArrayList<>(pageItems.size());
        for (int i = 0; i < pageItems.size(); i++) {
            MediaItem item = pageItems.get(i);
            List<MatchedStreamingOffer> offers = offerSignals
                    .getOrDefault(item.id(), MediaFilterSignals.EMPTY)
                    .regionOffers();
            views.add(new WatchlistItemView(
                    item,
                    seenFlags.get(i),
                    inProgressFlags.get(i),
                    userRatings.get(i),
                    lastWatchedDates.get(i),
                    offers
            ));
        }

        return new PagedWatchlistItems(
                views,
                page,
                size,
                totalItems,
                totalPages,
                hasMore,
                unseenCount,
                avgRating,
                topGenre
        );
    }

    private static Set<Genre> parseGenreCodes(String[] codes) {
        if (codes == null || codes.length == 0) {
            return Set.of();
        }
        Set<Genre> genres = new HashSet<>(codes.length);
        for (String code : codes) {
            if (code != null && !code.isBlank()) {
                genres.add(Genre.valueOf(code));
            }
        }
        return genres;
    }

    private static Condition buildTargetCondition(WatchlistTarget target, UserId actorId) {
        return switch (target) {
            case WatchlistTarget.Persisted persisted -> DSL.exists(
                    DSL.selectOne()
                            .from(WATCHLIST_ITEMS)
                            .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(persisted.id().value()))
                            .and(WATCHLIST_ITEMS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
            );
            case WatchlistTarget.Virtual virtual -> switch (virtual.kind()) {
                case SEEN -> DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name()))
                );
                case IN_PROGRESS -> DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.IN_PROGRESS.name()))
                );
                case REVIEWED -> DSL.exists(
                        DSL.selectOne()
                                .from(USER_MEDIA_RATINGS)
                                .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                ).or(DSL.exists(
                        DSL.selectOne()
                                .from(USER_REVIEWS)
                                .where(USER_REVIEWS.USER_ID.eq(actorId.value()))
                                .and(USER_REVIEWS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                ));
            };
        };
    }

    private static Condition buildFilterCondition(
            FilterCriteria criteria,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Condition seenCondition,
            Condition inProgressCondition,
            Condition ratedCondition
    ) {
        List<Condition> conditions = new ArrayList<>();

        if (criteria.minRating() != null || criteria.maxRating() != null) {
            Field<BigDecimal> ratingField = JooqQueryExpressionCompiler.effectiveRatingField(preference);
            conditions.add(ratingField.isNotNull());
            if (criteria.minRating() != null) {
                conditions.add(ratingField.ge(criteria.minRating().value()));
            }
            if (criteria.maxRating() != null) {
                conditions.add(ratingField.le(criteria.maxRating().value()));
            }
        }

        if (criteria.minYear() != null || criteria.maxYear() != null) {
            conditions.add(MEDIA_ITEMS.RELEASE_YEAR.isNotNull());
            if (criteria.minYear() != null) {
                conditions.add(MEDIA_ITEMS.RELEASE_YEAR.ge(criteria.minYear().value()));
            }
            if (criteria.maxYear() != null) {
                conditions.add(MEDIA_ITEMS.RELEASE_YEAR.le(criteria.maxYear().value()));
            }
        }

        if (criteria.minRuntime() != null || criteria.maxRuntime() != null) {
            conditions.add(MEDIA_ITEMS.RUNTIME_MINS.isNotNull());
            if (criteria.minRuntime() != null) {
                conditions.add(MEDIA_ITEMS.RUNTIME_MINS.ge(criteria.minRuntime()));
            }
            if (criteria.maxRuntime() != null) {
                conditions.add(MEDIA_ITEMS.RUNTIME_MINS.le(criteria.maxRuntime()));
            }
        }

        if (criteria.minVotes() != null || criteria.maxVotes() != null) {
            Field<Integer> votesField = JooqQueryExpressionCompiler.effectiveVotesField(preference);
            conditions.add(votesField.isNotNull());
            if (criteria.minVotes() != null) {
                conditions.add(votesField.ge(criteria.minVotes()));
            }
            if (criteria.maxVotes() != null) {
                conditions.add(votesField.le(criteria.maxVotes()));
            }
        }

        if (!criteria.genres().isEmpty()) {
            List<String> genreCodes = criteria.genres().stream().map(Genre::name).toList();
            conditions.add(DSL.exists(
                    DSL.selectOne()
                            .from(MEDIA_ITEM_GENRES)
                            .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                            .where(MEDIA_ITEM_GENRES.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                            .and(GENRES.CODE.in(genreCodes))
            ));
        }

        if (!criteria.mediaTypes().isEmpty()) {
            List<String> typeCodes = criteria.mediaTypes().stream().map(MediaType::name).toList();
            conditions.add(MEDIA_TYPES.CODE.in(typeCodes));
        }

        if (!criteria.originCountries().isEmpty()) {
            conditions.add(MEDIA_ITEMS.ORIGIN_COUNTRY.isNotNull()
                    .and(DSL.trim(MEDIA_ITEMS.ORIGIN_COUNTRY).ne(""))
                    .and(DSL.exists(
                            DSL.selectOne()
                                    .from(DSL.table(
                                            "unnest(string_to_array({0}, ',')) AS tok(val)",
                                            MEDIA_ITEMS.ORIGIN_COUNTRY
                                    ))
                                    .where(DSL.upper(DSL.trim(DSL.field("tok.val", String.class)))
                                            .in(criteria.originCountries()))
                    )));
        }

        if (!criteria.certifications().isEmpty()) {
            conditions.add(buildCertificationsCondition(criteria.certifications()));
        }

        if (!criteria.originalLanguages().isEmpty()) {
            conditions.add(MEDIA_ITEMS.ORIGINAL_LANGUAGE.isNotNull()
                    .and(DSL.lower(DSL.trim(MEDIA_ITEMS.ORIGINAL_LANGUAGE))
                            .in(criteria.originalLanguages())));
        }

        if (criteria.minSeasons() != null || criteria.maxSeasons() != null) {
            conditions.add(MEDIA_ITEMS.NUMBER_OF_SEASONS.isNotNull());
            if (criteria.minSeasons() != null) {
                conditions.add(MEDIA_ITEMS.NUMBER_OF_SEASONS.ge(criteria.minSeasons()));
            }
            if (criteria.maxSeasons() != null) {
                conditions.add(MEDIA_ITEMS.NUMBER_OF_SEASONS.le(criteria.maxSeasons()));
            }
        }

        if (!criteria.seriesStatuses().isEmpty()) {
            conditions.add(MEDIA_ITEMS.SERIES_STATUS.isNotNull()
                    .and(DSL.lower(DSL.trim(MEDIA_ITEMS.SERIES_STATUS))
                            .in(criteria.seriesStatuses())));
        }

        if (criteria.excludeSequels()) {
            conditions.add(JooqQueryExpressionCompiler.sequelCondition().not());
        }

        if (criteria.onlyOnMySubscriptions()) {
            conditions.add(JooqQueryExpressionCompiler.subscriptionCondition(subscriptions));
        }

        if (!criteria.keywords().isEmpty()) {
            List<Condition> keywordConds = new ArrayList<>(criteria.keywords().size());
            for (String keyword : criteria.keywords()) {
                keywordConds.add(JooqQueryExpressionCompiler.unifiedKeywordCondition(keyword));
            }
            conditions.add(DSL.or(keywordConds));
        }

        if (criteria.quickSearch() != null && !criteria.quickSearch().isBlank()) {
            conditions.add(JooqQueryExpressionCompiler.unifiedKeywordCondition(criteria.quickSearch()));
        }

        if (criteria.excludeSeen() && actorId != null) {
            conditions.add(seenCondition.not());
        }

        if (criteria.startedOnly()) {
            conditions.add(actorId == null ? DSL.falseCondition() : inProgressCondition);
        }

        if (criteria.compiledQuery() != null) {
            conditions.add(JooqQueryExpressionCompiler.compile(
                    criteria.compiledQuery(),
                    actorId,
                    preference,
                    effectiveRegion,
                    subscriptions,
                    seenCondition,
                    inProgressCondition,
                    ratedCondition
            ));
        }

        return conditions.isEmpty() ? DSL.trueCondition() : DSL.and(conditions);
    }

    static Condition unratedCondition() {
        return MEDIA_ITEMS.RATED.isNull()
                .or(DSL.trim(MEDIA_ITEMS.RATED).eq(""))
                .or(MEDIA_ITEMS.RATED.equalIgnoreCase("unrated"))
                .or(MEDIA_ITEMS.RATED.equalIgnoreCase("n/a"));
    }

    private static Condition buildCertificationsCondition(Set<String> certifications) {
        Condition isUnrated = unratedCondition();
        List<Condition> certConds = new ArrayList<>(certifications.size());
        for (String target : certifications) {
            if ("Unrated".equalsIgnoreCase(target)) {
                certConds.add(isUnrated);
            } else if ("Other".equalsIgnoreCase(target)) {
                certConds.add(isUnrated.not()
                        .and(DSL.upper(DSL.trim(MEDIA_ITEMS.RATED)).notIn(COMMON_CERTIFICATIONS)));
            } else {
                certConds.add(isUnrated.not().and(MEDIA_ITEMS.RATED.equalIgnoreCase(target)));
            }
        }
        return DSL.or(certConds);
    }

    private static List<OrderField<?>> buildOrderFields(
            SortBy sortBy,
            SortDirection sortDirection,
            ScoreSourcePreference preference,
            UserId actorId,
            Field<Boolean> filteredIsSeen,
            Field<Boolean> filteredIsInProgress
    ) {
        SortBy effectiveSort = sortBy == null ? SortBy.DEFAULT : sortBy;
        if (effectiveSort == SortBy.DEFAULT) {
            return List.of(MEDIA_ITEMS.ID.asc());
        }
        SortDirection effectiveDir = sortDirection == null ? defaultDirection(effectiveSort) : sortDirection;
        boolean asc = effectiveDir == SortDirection.ASC;
        SortField<String> titleTieBreaker = DSL.lower(MEDIA_ITEMS.TITLE).asc();

        OrderField<?> primary = switch (effectiveSort) {
            case DEFAULT -> MEDIA_ITEMS.ID.asc();
            case RATING -> directionalNullsLast(
                    JooqQueryExpressionCompiler.effectiveRatingField(preference), asc);
            case YEAR -> directionalNullsLast(MEDIA_ITEMS.RELEASE_YEAR, asc);
            case RUNTIME -> directionalNullsLast(MEDIA_ITEMS.RUNTIME_MINS, asc);
            case VOTES -> directionalNullsLast(
                    JooqQueryExpressionCompiler.effectiveVotesField(preference), asc);
            case TITLE -> asc
                    ? DSL.lower(MEDIA_ITEMS.TITLE).asc()
                    : DSL.lower(MEDIA_ITEMS.TITLE).desc();
            case UNSEEN -> asc ? filteredIsSeen.desc() : filteredIsSeen.asc();
            case STARTED -> asc ? filteredIsInProgress.asc() : filteredIsInProgress.desc();
            case MY_RATING -> {
                Field<BigDecimal> myRatingSubquery = actorId == null
                        ? DSL.inline((BigDecimal) null, BigDecimal.class)
                        : DSL.field(
                                DSL.select(USER_MEDIA_RATINGS.RATING)
                                        .from(USER_MEDIA_RATINGS)
                                        .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                        .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                        .limit(1)
                        );
                yield directionalNullsLast(myRatingSubquery, asc);
            }
            case WATCHED_AT -> {
                Field<LocalDate> watchedAtSubquery = actorId == null
                        ? DSL.inline((LocalDate) null, LocalDate.class)
                        : DSL.field(
                                DSL.select(DSL.max(USER_REVIEWS.WATCHED_AT))
                                        .from(USER_REVIEWS)
                                        .where(USER_REVIEWS.USER_ID.eq(actorId.value()))
                                        .and(USER_REVIEWS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        );
                yield directionalNullsLast(watchedAtSubquery, asc);
            }
            case APP_RATING -> {
                Field<BigDecimal> appRating = DSL.when(
                        MEDIA_ITEMS.APP_RATING_COUNT.gt(0).and(MEDIA_ITEMS.APP_RATING_SUM.isNotNull()),
                        DSL.round(
                                MEDIA_ITEMS.APP_RATING_SUM.cast(BigDecimal.class)
                                        .div(MEDIA_ITEMS.APP_RATING_COUNT.cast(BigDecimal.class)),
                                2
                        )
                ).otherwise((BigDecimal) null);
                yield directionalNullsLast(appRating, asc);
            }
        };

        return List.of(primary, titleTieBreaker, MEDIA_ITEMS.ID.asc());
    }

    private static <T> SortField<T> directionalNullsLast(Field<T> field, boolean asc) {
        return asc ? field.asc().nullsLast() : field.desc().nullsLast();
    }

    private static SortDirection defaultDirection(SortBy sortBy) {
        return switch (sortBy) {
            case TITLE -> SortDirection.ASC;
            case DEFAULT, RATING, YEAR, RUNTIME, VOTES, UNSEEN, STARTED, MY_RATING, WATCHED_AT, APP_RATING ->
                    SortDirection.DESC;
        };
    }
}
