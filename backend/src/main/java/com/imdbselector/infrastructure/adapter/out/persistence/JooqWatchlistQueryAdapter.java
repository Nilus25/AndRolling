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
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record;
import org.jooq.Record3;
import org.jooq.SortField;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
        Field<Integer> totalCountField = DSL.count().as("total_count");
        Field<Integer> unseenCountField = (actorId == null
                ? DSL.count()
                : DSL.count().filterWhere(seenCondition.not())).as("unseen_count");
        Field<BigDecimal> ratingSumField = DSL.sum(effectiveRating).as("rating_sum");
        Field<Integer> ratedCountField = DSL.count(effectiveRating).as("rated_count");

        Record statsRecord = dsl.select(totalCountField, unseenCountField, ratingSumField, ratedCountField)
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(whereCondition)
                .fetchOne();

        int totalItems = statsRecord == null || statsRecord.get(totalCountField) == null
                ? 0
                : statsRecord.get(totalCountField);
        int unseenCount = statsRecord == null || statsRecord.get(unseenCountField) == null
                ? 0
                : statsRecord.get(unseenCountField);
        BigDecimal ratingSum = statsRecord == null ? null : statsRecord.get(ratingSumField);
        Integer ratedCountRaw = statsRecord == null ? null : statsRecord.get(ratedCountField);
        int ratedCount = ratedCountRaw == null ? 0 : ratedCountRaw;
        BigDecimal avgRating = (ratedCount == 0 || ratingSum == null)
                ? null
                : ratingSum.divide(BigDecimal.valueOf(ratedCount), 1, RoundingMode.HALF_UP);

        String topGenre = fetchTopGenre(whereCondition);
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        long offset = (long) page * (long) size;
        boolean hasMore = offset + size < totalItems;

        if (totalItems == 0 || offset >= totalItems) {
            return new PagedWatchlistItems(
                    List.of(),
                    page,
                    size,
                    totalItems,
                    totalPages,
                    false,
                    unseenCount,
                    avgRating,
                    topGenre
            );
        }

        List<OrderField<?>> orderFields = buildOrderFields(
                sortBy,
                sortDirection,
                effectivePreference,
                actorId,
                seenCondition,
                inProgressCondition
        );

        List<Record> pageRows = dsl.select(JooqMediaItemRepository.MEDIA_ITEM_SELECT_FIELDS)
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(whereCondition)
                .orderBy(orderFields)
                .limit(size)
                .offset((int) offset)
                .fetch()
                .map(r -> (Record) r);

        List<MediaItem> pageItems = JooqMediaItemRepository.mapRowsWithGenres(dsl, pageRows);
        List<WatchlistItemView> views = hydratePageViews(
                pageItems,
                actorId,
                effectiveCriteria,
                effectiveWatchRegion,
                effectiveSubscriptions
        );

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

    private String fetchTopGenre(Condition whereCondition) {
        Field<Integer> genreCountField = DSL.count().as("genre_count");
        Record topGenreRecord = dsl.select(GENRES.LABEL, genreCountField)
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .innerJoin(MEDIA_ITEM_GENRES).on(MEDIA_ITEM_GENRES.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                .where(whereCondition)
                .groupBy(GENRES.LABEL)
                .orderBy(genreCountField.desc(), GENRES.LABEL.asc())
                .limit(1)
                .fetchOne();
        return topGenreRecord == null ? null : topGenreRecord.get(GENRES.LABEL);
    }

    private List<WatchlistItemView> hydratePageViews(
            List<MediaItem> pageItems,
            UserId actorId,
            FilterCriteria criteria,
            RegionCode effectiveRegion,
            Set<UserSubscription> effectiveSubscriptions
    ) {
        if (pageItems.isEmpty()) {
            return List.of();
        }
        List<UUID> pageUuids = pageItems.stream().map(item -> item.id().value()).toList();
        Set<MediaId> seenIds = new HashSet<>();
        Set<MediaId> inProgressIds = new HashSet<>();
        Map<MediaId, BigDecimal> userRatings = new HashMap<>();
        Map<MediaId, LocalDate> lastWatchedDates = new HashMap<>();

        if (actorId != null) {
            dsl.select(USER_SEEN_MEDIA.MEDIA_ID, USER_SEEN_MEDIA.STATUS)
                    .from(USER_SEEN_MEDIA)
                    .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                    .and(USER_SEEN_MEDIA.MEDIA_ID.in(pageUuids))
                    .fetch()
                    .forEach(r -> {
                        MediaId mediaId = new MediaId(r.get(USER_SEEN_MEDIA.MEDIA_ID));
                        String status = r.get(USER_SEEN_MEDIA.STATUS);
                        if (ProgressStatus.SEEN.name().equals(status)) {
                            seenIds.add(mediaId);
                        } else if (ProgressStatus.IN_PROGRESS.name().equals(status)) {
                            inProgressIds.add(mediaId);
                        }
                    });

            dsl.select(USER_MEDIA_RATINGS.MEDIA_ID, USER_MEDIA_RATINGS.RATING)
                    .from(USER_MEDIA_RATINGS)
                    .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                    .and(USER_MEDIA_RATINGS.MEDIA_ID.in(pageUuids))
                    .fetch()
                    .forEach(r -> userRatings.put(
                            new MediaId(r.get(USER_MEDIA_RATINGS.MEDIA_ID)),
                            r.get(USER_MEDIA_RATINGS.RATING)
                    ));

            dsl.select(USER_REVIEWS.MEDIA_ID, DSL.max(USER_REVIEWS.WATCHED_AT))
                    .from(USER_REVIEWS)
                    .where(USER_REVIEWS.USER_ID.eq(actorId.value()))
                    .and(USER_REVIEWS.MEDIA_ID.in(pageUuids))
                    .groupBy(USER_REVIEWS.MEDIA_ID)
                    .fetch()
                    .forEach(r -> {
                        LocalDate watchedAt = r.value2();
                        if (watchedAt != null) {
                            lastWatchedDates.put(new MediaId(r.value1()), watchedAt);
                        }
                    });
        }

        Map<MediaId, MediaFilterSignals> offerSignals = Map.of();
        if (mediaFilterLookupPort != null
                && criteria.onlyOnMySubscriptions()
                && effectiveSubscriptions != null
                && !effectiveSubscriptions.isEmpty()) {
            Set<MediaId> pageMediaIds = pageItems.stream().map(MediaItem::id).collect(Collectors.toSet());
            offerSignals = mediaFilterLookupPort.loadSignals(
                    pageMediaIds,
                    effectiveRegion,
                    false,
                    false,
                    false,
                    false,
                    effectiveSubscriptions
            );
        }

        List<WatchlistItemView> views = new ArrayList<>(pageItems.size());
        for (MediaItem item : pageItems) {
            List<MatchedStreamingOffer> offers = offerSignals
                    .getOrDefault(item.id(), MediaFilterSignals.EMPTY)
                    .regionOffers();
            views.add(new WatchlistItemView(
                    item,
                    seenIds.contains(item.id()),
                    inProgressIds.contains(item.id()),
                    userRatings.get(item.id()),
                    lastWatchedDates.get(item.id()),
                    offers
            ));
        }
        return views;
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
            Condition seenCondition,
            Condition inProgressCondition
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
            case UNSEEN -> {
                Field<Boolean> seenField = DSL.when(seenCondition, true).otherwise(false);
                yield asc ? seenField.desc() : seenField.asc();
            }
            case STARTED -> {
                Field<Boolean> startedField = DSL.when(inProgressCondition, true).otherwise(false);
                yield asc ? startedField.asc() : startedField.desc();
            }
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
