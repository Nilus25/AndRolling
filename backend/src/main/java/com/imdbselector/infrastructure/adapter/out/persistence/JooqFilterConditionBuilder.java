package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.USER_MEDIA_RATINGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;

final class JooqFilterConditionBuilder {
    private JooqFilterConditionBuilder() {
    }

    static Condition seenCondition(UserId actorId) {
        return actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name()))
                );
    }

    static Condition inProgressCondition(UserId actorId) {
        return actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_SEEN_MEDIA)
                                .where(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.IN_PROGRESS.name()))
                );
    }

    static Condition ratedCondition(UserId actorId) {
        return actorId == null
                ? DSL.falseCondition()
                : DSL.exists(
                        DSL.selectOne()
                                .from(USER_MEDIA_RATINGS)
                                .where(USER_MEDIA_RATINGS.USER_ID.eq(actorId.value()))
                                .and(USER_MEDIA_RATINGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                );
    }

    static Condition buildFilterCondition(
            FilterCriteria criteria,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions
    ) {
        return buildFilterCondition(
                criteria,
                actorId,
                preference,
                effectiveRegion,
                subscriptions,
                Map.of()
        );
    }

    static Condition buildFilterCondition(
            FilterCriteria criteria,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        return buildFilterCondition(
                criteria,
                actorId,
                preference,
                effectiveRegion,
                subscriptions,
                seenCondition(actorId),
                inProgressCondition(actorId),
                ratedCondition(actorId),
                resolvedListTargets
        );
    }

    static Condition buildFilterCondition(
            FilterCriteria criteria,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Condition seenCondition,
            Condition inProgressCondition,
            Condition ratedCondition
    ) {
        return buildFilterCondition(
                criteria,
                actorId,
                preference,
                effectiveRegion,
                subscriptions,
                seenCondition,
                inProgressCondition,
                ratedCondition,
                Map.of()
        );
    }

    static Condition buildFilterCondition(
            FilterCriteria criteria,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Condition seenCondition,
            Condition inProgressCondition,
            Condition ratedCondition,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        if (criteria == null) {
            return DSL.trueCondition();
        }
        Map<String, WatchlistTarget> effectiveListTargets = resolvedListTargets == null
                ? Map.of()
                : resolvedListTargets;
        ScoreSourcePreference effectivePreference = preference == null
                ? ScoreSourcePreference.OMDB
                : preference;
        List<Condition> conditions = new ArrayList<>();

        if (criteria.minRating() != null || criteria.maxRating() != null) {
            Field<BigDecimal> ratingField = JooqQueryExpressionCompiler.effectiveRatingField(effectivePreference);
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
            Field<Integer> votesField = JooqQueryExpressionCompiler.effectiveVotesField(effectivePreference);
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
            conditions.add(JooqQueryExpressionCompiler.noSequelsCondition(actorId));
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

        if (!criteria.includeLists().isEmpty()) {
            List<Condition> includeConds = new ArrayList<>(criteria.includeLists().size());
            for (String ref : criteria.includeLists()) {
                includeConds.add(resolveListTargetCondition(ref, effectiveListTargets, actorId));
            }
            conditions.add(DSL.or(includeConds));
        }

        if (!criteria.excludeLists().isEmpty()) {
            for (String ref : criteria.excludeLists()) {
                conditions.add(resolveListTargetCondition(ref, effectiveListTargets, actorId).not());
            }
        }

        if (criteria.compiledQuery() != null) {
            conditions.add(JooqQueryExpressionCompiler.compile(
                    criteria.compiledQuery(),
                    actorId,
                    effectivePreference,
                    effectiveRegion,
                    subscriptions,
                    seenCondition,
                    inProgressCondition,
                    ratedCondition,
                    effectiveListTargets
            ));
        }

        return conditions.isEmpty() ? DSL.trueCondition() : DSL.and(conditions);
    }

    static Condition resolveListTargetCondition(
            String rawRef,
            Map<String, WatchlistTarget> resolvedListTargets,
            UserId actorId
    ) {
        if (resolvedListTargets == null || resolvedListTargets.isEmpty()) {
            return DSL.falseCondition();
        }
        String key = MediaEvaluationContext.normalizeListRefKey(rawRef);
        if (key.isEmpty()) {
            return DSL.falseCondition();
        }
        WatchlistTarget target = resolvedListTargets.get(key);
        if (target == null) {
            return DSL.falseCondition();
        }
        return JooqWatchlistQueryAdapter.buildTargetCondition(target, actorId);
    }

    static Condition unratedCondition() {
        return MediaCreditRoles.unratedCondition();
    }

    private static Condition buildCertificationsCondition(Set<String> certifications) {
        Condition isUnrated = unratedCondition();
        List<Condition> certConds = new ArrayList<>(certifications.size());
        for (String target : certifications) {
            if ("Unrated".equalsIgnoreCase(target)) {
                certConds.add(isUnrated);
            } else if ("Other".equalsIgnoreCase(target)) {
                certConds.add(isUnrated.not()
                        .and(DSL.upper(DSL.trim(MEDIA_ITEMS.RATED)).notIn(MediaItem.COMMON_CERTIFICATIONS)));
            } else {
                certConds.add(isUnrated.not().and(MEDIA_ITEMS.RATED.equalIgnoreCase(target)));
            }
        }
        return DSL.or(certConds);
    }
}
