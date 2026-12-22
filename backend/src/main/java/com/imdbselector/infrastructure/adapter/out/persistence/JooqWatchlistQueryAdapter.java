package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.usecase.watchlist.FilterSignalRequirements;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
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
            int size,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        FilterCriteria effectiveCriteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        ScoreSourcePreference effectivePreference = scoreSourcePreference == null
                ? ScoreSourcePreference.OMDB
                : scoreSourcePreference;
        Map<String, WatchlistTarget> effectiveListTargets = resolvedListTargets == null
                ? Map.of()
                : resolvedListTargets;

        Condition seenCondition = JooqFilterConditionBuilder.seenCondition(actorId);
        Condition inProgressCondition = JooqFilterConditionBuilder.inProgressCondition(actorId);
        Condition ratedCondition = JooqFilterConditionBuilder.ratedCondition(actorId);

        Condition whereCondition = buildTargetCondition(target, actorId)
                .and(JooqFilterConditionBuilder.buildFilterCondition(
                        effectiveCriteria,
                        actorId,
                        effectivePreference,
                        effectiveWatchRegion,
                        effectiveSubscriptions,
                        seenCondition,
                        inProgressCondition,
                        ratedCondition,
                        effectiveListTargets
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

        CommonTableExpression<?> topGenreCte = DSL.name("top_genre").as(
                DSL.select(GENRES.LABEL.as("top_genre"))
                        .from(DSL.table(DSL.name("filtered")))
                        .innerJoin(MEDIA_ITEM_GENRES).on(MEDIA_ITEM_GENRES.MEDIA_ID.eq(filteredId))
                        .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                        .groupBy(GENRES.LABEL)
                        .orderBy(DSL.count().desc(), GENRES.LABEL.asc())
                        .limit(1)
        );

        List<OrderField<?>> orderFields = buildOrderFields(
                target,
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
        boolean needsSubscriptionOffers = FilterSignalRequirements.from(effectiveCriteria)
                .requiresFacet(SignalFacet.SUBSCRIPTION_OFFERS);
        if (!pageItems.isEmpty()
                && mediaFilterLookupPort != null
                && needsSubscriptionOffers
                && effectiveSubscriptions != null
                && !effectiveSubscriptions.isEmpty()) {
            Set<MediaId> pageMediaIds = new HashSet<>(pageItems.size());
            for (MediaItem item : pageItems) {
                pageMediaIds.add(item.id());
            }
            offerSignals = mediaFilterLookupPort.loadSignals(
                    pageMediaIds,
                    actorId,
                    effectiveWatchRegion,
                    EnumSet.of(SignalFacet.SUBSCRIPTION_OFFERS),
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

    @Override
    public List<MediaId> queryMatchingMediaIds(
            WatchlistTarget target,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            ScoreSourcePreference scoreSourcePreference,
            int maxResults,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        if (maxResults <= 0) {
            return List.of();
        }
        FilterCriteria effectiveCriteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        ScoreSourcePreference effectivePreference = scoreSourcePreference == null
                ? ScoreSourcePreference.OMDB
                : scoreSourcePreference;
        Map<String, WatchlistTarget> effectiveListTargets = resolvedListTargets == null
                ? Map.of()
                : resolvedListTargets;

        Condition seenCondition = JooqFilterConditionBuilder.seenCondition(actorId);
        Condition inProgressCondition = JooqFilterConditionBuilder.inProgressCondition(actorId);
        Condition ratedCondition = JooqFilterConditionBuilder.ratedCondition(actorId);

        Condition whereCondition = buildTargetCondition(target, actorId)
                .and(JooqFilterConditionBuilder.buildFilterCondition(
                        effectiveCriteria,
                        actorId,
                        effectivePreference,
                        effectiveWatchRegion,
                        effectiveSubscriptions,
                        seenCondition,
                        inProgressCondition,
                        ratedCondition,
                        effectiveListTargets
                ));

        Field<Boolean> isSeenExpr = actorId == null
                ? DSL.inline(false)
                : DSL.when(seenCondition, true).otherwise(false);
        Field<Boolean> isInProgressExpr = actorId == null
                ? DSL.inline(false)
                : DSL.when(inProgressCondition, true).otherwise(false);
        List<OrderField<?>> orderFields = buildOrderFields(
                target,
                SortBy.DEFAULT,
                SortDirection.DESC,
                effectivePreference,
                actorId,
                isSeenExpr,
                isInProgressExpr
        );

        return dsl.select(MEDIA_ITEMS.ID)
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(whereCondition)
                .orderBy(orderFields)
                .limit(maxResults)
                .fetch(r -> new MediaId(r.value1()));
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

    @Override
    public int countTargetItems(WatchlistTarget target, UserId actorId) {
        if (target == null || target instanceof WatchlistTarget.Empty) {
            return 0;
        }
        Integer count = dsl.selectCount()
                .from(MEDIA_ITEMS)
                .where(buildTargetCondition(target, actorId))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    static Condition buildTargetCondition(WatchlistTarget target, UserId actorId) {
        if (target == null) {
            return DSL.falseCondition();
        }
        return switch (target) {
            case WatchlistTarget.Empty ignored -> DSL.falseCondition();
            case WatchlistTarget.Persisted persisted -> DSL.exists(
                    DSL.selectOne()
                            .from(WATCHLIST_ITEMS)
                            .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(persisted.id().value()))
                            .and(WATCHLIST_ITEMS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
            );
            case WatchlistTarget.Virtual virtual -> {
                if (actorId == null) {
                    yield DSL.falseCondition();
                }
                yield switch (virtual.kind()) {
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
            }
            case WatchlistTarget.Dynamic dynamic -> {
                List<Condition> sourceConds = new ArrayList<>(dynamic.sources().size());
                for (WatchlistTarget source : dynamic.sources()) {
                    sourceConds.add(buildTargetCondition(source, actorId));
                }
                if (sourceConds.isEmpty()) {
                    yield DSL.falseCondition();
                }
                yield switch (dynamic.operator()) {
                    case UNION -> DSL.or(sourceConds);
                    case INTERSECTION -> DSL.and(sourceConds);
                    case DIFFERENCE -> sourceConds.size() < 2
                            ? DSL.falseCondition()
                            : sourceConds.get(0).and(sourceConds.get(1).not());
                };
            }
        };
    }

    private static List<OrderField<?>> buildOrderFields(
            WatchlistTarget target,
            SortBy sortBy,
            SortDirection sortDirection,
            ScoreSourcePreference preference,
            UserId actorId,
            Field<Boolean> filteredIsSeen,
            Field<Boolean> filteredIsInProgress
    ) {
        SortBy rawSort = sortBy == null ? SortBy.DEFAULT : sortBy;
        SortBy effectiveSort = rawSort == SortBy.DEFAULT ? SortBy.ADDED_AT : rawSort;
        SortDirection effectiveDir = rawSort == SortBy.DEFAULT
                ? SortDirection.DESC
                : (sortDirection == null ? defaultDirection(effectiveSort) : sortDirection);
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
            case APP_RATING -> directionalNullsLast(MediaCreditRoles.appRatingField(), asc);
            case ADDED_AT -> directionalNullsLast(addedAtOrderField(target, actorId), asc);
        };

        return List.of(primary, titleTieBreaker, MEDIA_ITEMS.ID.asc());
    }

    private static Field<OffsetDateTime> addedAtOrderField(WatchlistTarget target, UserId actorId) {
        return switch (target) {
            case WatchlistTarget.Persisted persisted -> DSL.field(
                    DSL.select(WATCHLIST_ITEMS.ADDED_AT)
                            .from(WATCHLIST_ITEMS)
                            .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(persisted.id().value()))
                            .and(WATCHLIST_ITEMS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                            .limit(1)
            );
            case WatchlistTarget.Virtual virtual -> {
                if (actorId == null) {
                    yield DSL.inline((OffsetDateTime) null, OffsetDateTime.class);
                }
                yield switch (virtual.kind()) {
                    case SEEN, IN_PROGRESS -> DSL.field(
                            DSL.select(USER_SEEN_MEDIA.SEEN_AT)
                                    .from(USER_SEEN_MEDIA)
                                    .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                    .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                    .and(USER_SEEN_MEDIA.STATUS.eq(
                                            virtual.kind() == VirtualWatchlistKind.SEEN
                                                    ? ProgressStatus.SEEN.name()
                                                    : ProgressStatus.IN_PROGRESS.name()))
                                    .limit(1)
                    );
                    case REVIEWED -> {
                        Field<OffsetDateTime> ratingAt = DSL.field(
                                DSL.select(USER_MEDIA_RATINGS.UPDATED_AT)
                                        .from(USER_MEDIA_RATINGS)
                                        .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                        .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                        .limit(1)
                        );
                        Field<OffsetDateTime> reviewAt = DSL.field(
                                DSL.select(DSL.max(USER_REVIEWS.UPDATED_AT))
                                        .from(USER_REVIEWS)
                                        .where(USER_REVIEWS.USER_ID.eq(actorId.value()))
                                        .and(USER_REVIEWS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        );
                        yield DSL.coalesce(
                                DSL.greatest(
                                        DSL.coalesce(ratingAt, reviewAt),
                                        DSL.coalesce(reviewAt, ratingAt)
                                ),
                                ratingAt,
                                reviewAt
                        );
                    }
                };
            }
            case WatchlistTarget.Dynamic dynamic -> {
                List<UUID> persistedIds = new ArrayList<>();
                for (WatchlistTarget source : dynamic.sources()) {
                    if (source instanceof WatchlistTarget.Persisted persisted) {
                        persistedIds.add(persisted.id().value());
                    }
                }
                if (persistedIds.isEmpty()) {
                    yield DSL.inline((OffsetDateTime) null, OffsetDateTime.class);
                }
                yield DSL.field(
                        DSL.select(DSL.max(WATCHLIST_ITEMS.ADDED_AT))
                                .from(WATCHLIST_ITEMS)
                                .where(WATCHLIST_ITEMS.WATCHLIST_ID.in(persistedIds))
                                .and(WATCHLIST_ITEMS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                );
            }
            case WatchlistTarget.Empty ignored -> DSL.inline((OffsetDateTime) null, OffsetDateTime.class);
        };
    }

    private static <T> SortField<T> directionalNullsLast(Field<T> field, boolean asc) {
        return asc ? field.asc().nullsLast() : field.desc().nullsLast();
    }

    private static SortDirection defaultDirection(SortBy sortBy) {
        return switch (sortBy) {
            case TITLE -> SortDirection.ASC;
            case DEFAULT, RATING, YEAR, RUNTIME, VOTES, UNSEEN, STARTED, MY_RATING, WATCHED_AT, APP_RATING, ADDED_AT ->
                    SortDirection.DESC;
        };
    }
}
