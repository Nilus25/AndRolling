package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.domain.query.ComparisonOperator;
import com.imdbselector.domain.query.QueryExpression;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.infrastructure.jooq.tables.MediaItems;
import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_PROVIDERS;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
import static com.imdbselector.infrastructure.jooq.Tables.WATCH_PROVIDERS;

final class JooqQueryExpressionCompiler {
    private JooqQueryExpressionCompiler() {
    }

    static Condition compile(
            QueryExpression expression,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Condition seenCondition,
            Condition inProgressCondition,
            Condition ratedCondition
    ) {
        return compile(
                expression,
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

    static Condition compile(
            QueryExpression expression,
            UserId actorId,
            ScoreSourcePreference preference,
            RegionCode effectiveRegion,
            Set<UserSubscription> subscriptions,
            Condition seenCondition,
            Condition inProgressCondition,
            Condition ratedCondition,
            Map<String, WatchlistTarget> resolvedListTargets
    ) {
        if (expression == null) {
            return DSL.trueCondition();
        }
        return switch (expression) {
            case QueryExpression.And and -> compile(and.left(), actorId, preference, effectiveRegion, subscriptions,
                    seenCondition, inProgressCondition, ratedCondition, resolvedListTargets)
                    .and(compile(and.right(), actorId, preference, effectiveRegion, subscriptions,
                            seenCondition, inProgressCondition, ratedCondition, resolvedListTargets));
            case QueryExpression.Or or -> compile(or.left(), actorId, preference, effectiveRegion, subscriptions,
                    seenCondition, inProgressCondition, ratedCondition, resolvedListTargets)
                    .or(compile(or.right(), actorId, preference, effectiveRegion, subscriptions,
                            seenCondition, inProgressCondition, ratedCondition, resolvedListTargets));
            case QueryExpression.Not not -> compile(not.operand(), actorId, preference, effectiveRegion, subscriptions,
                    seenCondition, inProgressCondition, ratedCondition, resolvedListTargets).not();
            case QueryExpression.GenreMatch genreMatch -> DSL.exists(
                    DSL.selectOne()
                            .from(MEDIA_ITEM_GENRES)
                            .innerJoin(GENRES).on(GENRES.ID.eq(MEDIA_ITEM_GENRES.GENRE_ID))
                            .where(MEDIA_ITEM_GENRES.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                            .and(GENRES.CODE.eq(genreMatch.genre().name()))
            );
            case QueryExpression.MediaTypeMatch mediaTypeMatch -> MEDIA_TYPES.CODE.eq(mediaTypeMatch.mediaType().name());
            case QueryExpression.NumericComparison numeric -> compileNumeric(numeric, preference);
            case QueryExpression.TextMatch text -> compileText(text, effectiveRegion);
            case QueryExpression.SeenMatch seen -> actorId == null
                    ? (seen.expectedSeen() ? DSL.falseCondition() : DSL.trueCondition())
                    : (seen.expectedSeen() ? seenCondition : seenCondition.not());
            case QueryExpression.StartedMatch started -> actorId == null
                    ? (started.expectedStarted() ? DSL.falseCondition() : DSL.trueCondition())
                    : (started.expectedStarted() ? inProgressCondition : inProgressCondition.not());
            case QueryExpression.RatedMatch rated -> actorId == null
                    ? (rated.expectedRated() ? DSL.falseCondition() : DSL.trueCondition())
                    : (rated.expectedRated() ? ratedCondition : ratedCondition.not());
            case QueryExpression.SequelMatch sequel -> sequel.expectedSequel()
                    ? sequelCondition()
                    : noSequelsCondition(actorId);
            case QueryExpression.SubscriptionMatch sub -> {
                Condition onSub = subscriptionCondition(subscriptions);
                yield sub.expectedOnSubscription() ? onSub : onSub.not();
            }
            case QueryExpression.ListMatch listMatch -> JooqFilterConditionBuilder.resolveListTargetCondition(
                    listMatch.rawRef(),
                    resolvedListTargets,
                    actorId
            );
        };
    }

    static Condition sequelCondition() {
        return MEDIA_ITEMS.TMDB_COLLECTION_ID.isNotNull()
                .and(MEDIA_ITEMS.TMDB_COLLECTION_ID.gt(0L))
                .and(MEDIA_ITEMS.COLLECTION_POSITION.isNotNull())
                .and(MEDIA_ITEMS.COLLECTION_POSITION.gt(1));
    }

    static Condition noSequelsCondition(UserId actorId) {
        if (actorId == null) {
            return sequelCondition().not();
        }
        MediaItems prevItem = MEDIA_ITEMS.as("prev_media_item");
        Condition previousPartSeen = DSL.exists(
                DSL.selectOne()
                        .from(prevItem)
                        .join(USER_SEEN_MEDIA).on(USER_SEEN_MEDIA.MEDIA_ID.eq(prevItem.ID))
                        .where(prevItem.TMDB_COLLECTION_ID.eq(MEDIA_ITEMS.TMDB_COLLECTION_ID))
                        .and(prevItem.COLLECTION_POSITION.eq(MEDIA_ITEMS.COLLECTION_POSITION.minus(1)))
                        .and(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                        .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name()))
        );
        return sequelCondition().not().or(sequelCondition().and(previousPartSeen));
    }

    static Condition subscriptionCondition(Set<UserSubscription> subscriptions) {
        if (subscriptions == null || subscriptions.isEmpty()) {
            return DSL.falseCondition();
        }
        List<Condition> pairConditions = new ArrayList<>(subscriptions.size());
        for (UserSubscription subscription : subscriptions) {
            pairConditions.add(
                    MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID.eq(subscription.providerId())
                            .and(MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(subscription.regionCode().value()))
            );
        }
        return DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_WATCH_PROVIDERS)
                        .where(MEDIA_WATCH_PROVIDERS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(DSL.or(pairConditions))
        );
    }

    static Condition unifiedKeywordCondition(String rawNeedle) {
        String pattern = toLikePattern(rawNeedle);
        return ilikeField(MEDIA_ITEMS.TITLE, pattern)
                .or(ilikeField(MEDIA_ITEMS.ORIGINAL_TITLE, pattern))
                .or(ilikeField(MEDIA_ITEMS.DIRECTOR, pattern))
                .or(ilikeField(MEDIA_ITEMS.TAGLINE, pattern))
                .or(ilikeField(MEDIA_ITEMS.AWARDS_TEXT, pattern))
                .or(personRoleCondition(pattern, null))
                .or(studioCondition(pattern))
                .or(tagCondition(pattern));
    }

    static Field<BigDecimal> effectiveRatingField(ScoreSourcePreference preference) {
        Field<BigDecimal> appRating = MediaCreditRoles.appRatingField();
        if (preference == ScoreSourcePreference.ANDROLLING) {
            return DSL.coalesce(appRating, MEDIA_ITEMS.TMDB_RATING, MEDIA_ITEMS.IMDB_RATING);
        }
        if (preference == ScoreSourcePreference.TMDB) {
            return DSL.coalesce(MEDIA_ITEMS.TMDB_RATING, MEDIA_ITEMS.IMDB_RATING);
        }
        return DSL.coalesce(MEDIA_ITEMS.IMDB_RATING, MEDIA_ITEMS.TMDB_RATING);
    }

    static Field<Integer> effectiveVotesField(ScoreSourcePreference preference) {
        Field<Integer> appVotes = DSL.when(
                MEDIA_ITEMS.APP_RATING_COUNT.gt(0),
                MEDIA_ITEMS.APP_RATING_COUNT
        ).otherwise((Integer) null);
        if (preference == ScoreSourcePreference.ANDROLLING) {
            return DSL.coalesce(appVotes, MEDIA_ITEMS.TMDB_VOTES, MEDIA_ITEMS.IMDB_VOTES);
        }
        if (preference == ScoreSourcePreference.TMDB) {
            return DSL.coalesce(MEDIA_ITEMS.TMDB_VOTES, MEDIA_ITEMS.IMDB_VOTES);
        }
        return DSL.coalesce(MEDIA_ITEMS.IMDB_VOTES, MEDIA_ITEMS.TMDB_VOTES);
    }

    static String toLikePattern(String needle) {
        String escaped = needle.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    static Condition ilikeField(Field<String> field, String pattern) {
        return field.isNotNull().and(field.likeIgnoreCase(pattern, '\\'));
    }

    private static Condition compileNumeric(
            QueryExpression.NumericComparison numeric,
            ScoreSourcePreference preference
    ) {
        BigDecimal targetDecimal = BigDecimal.valueOf(numeric.target());
        return switch (numeric.field()) {
            case RATING -> compareDecimal(effectiveRatingField(preference), numeric.operator(), targetDecimal);
            case IMDB_RATING -> compareDecimal(MEDIA_ITEMS.IMDB_RATING, numeric.operator(), targetDecimal);
            case TMDB_RATING -> compareDecimal(MEDIA_ITEMS.TMDB_RATING, numeric.operator(), targetDecimal);
            case RT_SCORE -> compareNumber(MEDIA_ITEMS.RT_CRITIC_SCORE, numeric.operator(), numeric.target());
            case MC_SCORE -> compareNumber(MEDIA_ITEMS.METACRITIC_SCORE, numeric.operator(), numeric.target());
            case APP_RATING -> compareDecimal(MediaCreditRoles.appRatingField(), numeric.operator(), targetDecimal);
            case POPULARITY -> compareDecimal(MEDIA_ITEMS.TMDB_POPULARITY, numeric.operator(), targetDecimal);
            case YEAR -> compareNumber(MEDIA_ITEMS.RELEASE_YEAR, numeric.operator(), numeric.target());
            case RUNTIME -> compareNumber(MEDIA_ITEMS.RUNTIME_MINS, numeric.operator(), numeric.target());
            case VOTES -> compareNumber(effectiveVotesField(preference), numeric.operator(), numeric.target());
            case IMDB_VOTES -> compareNumber(MEDIA_ITEMS.IMDB_VOTES, numeric.operator(), numeric.target());
            case TMDB_VOTES -> compareNumber(MEDIA_ITEMS.TMDB_VOTES, numeric.operator(), numeric.target());
            case SEASONS -> compareNumber(MEDIA_ITEMS.NUMBER_OF_SEASONS, numeric.operator(), numeric.target());
            case EPISODES -> compareNumber(MEDIA_ITEMS.NUMBER_OF_EPISODES, numeric.operator(), numeric.target());
        };
    }

    private static Condition compileText(QueryExpression.TextMatch text, RegionCode effectiveRegion) {
        String pattern = toLikePattern(text.lowerNeedle());
        return switch (text.field()) {
            case TITLE -> ilikeField(MEDIA_ITEMS.TITLE, pattern)
                    .or(ilikeField(MEDIA_ITEMS.ORIGINAL_TITLE, pattern));
            case DIRECTOR -> ilikeField(MEDIA_ITEMS.DIRECTOR, pattern)
                    .or(personRoleCondition(pattern, MediaCreditRoles.DIRECTOR_ROLES));
            case KEYWORD -> unifiedKeywordCondition(text.lowerNeedle());
            case PERSON -> ilikeField(MEDIA_ITEMS.DIRECTOR, pattern)
                    .or(personRoleCondition(pattern, null));
            case ACTOR -> personRoleCondition(pattern, MediaCreditRoles.ACTOR_ROLES);
            case WRITER -> personRoleCondition(pattern, MediaCreditRoles.WRITER_ROLES);
            case COMPOSER -> personRoleCondition(pattern, MediaCreditRoles.COMPOSER_ROLES);
            case CINEMATOGRAPHER -> personRoleCondition(pattern, MediaCreditRoles.CINEMATOGRAPHER_ROLES);
            case CREATOR -> personRoleCondition(pattern, MediaCreditRoles.CREATOR_ROLES);
            case STUDIO -> studioCondition(pattern);
            case TAG -> tagCondition(pattern);
            case PROVIDER -> providerCondition(pattern, effectiveRegion);
            case COUNTRY -> ilikeField(MEDIA_ITEMS.ORIGIN_COUNTRY, pattern);
            case LANGUAGE -> ilikeField(MEDIA_ITEMS.ORIGINAL_LANGUAGE, pattern);
            case CERTIFICATION -> {
                if ("unrated".equals(text.lowerNeedle())) {
                    yield MediaCreditRoles.unratedCondition();
                }
                yield ilikeField(MEDIA_ITEMS.RATED, pattern);
            }
            case SERIES_STATUS -> ilikeField(MEDIA_ITEMS.SERIES_STATUS, pattern);
            case AWARDS -> ilikeField(MEDIA_ITEMS.AWARDS_TEXT, pattern);
        };
    }

    private static Condition personRoleCondition(String pattern, List<String> roles) {
        Condition roleCond = roles == null
                ? DSL.trueCondition()
                : MEDIA_CREDITS.ROLE.in(roles);
        return DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_CREDITS)
                        .innerJoin(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                        .where(MEDIA_CREDITS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(roleCond)
                        .and(PEOPLE.NAME.likeIgnoreCase(pattern, '\\'))
        );
    }

    private static Condition studioCondition(String pattern) {
        return DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_STUDIOS)
                        .innerJoin(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                        .where(MEDIA_STUDIOS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(STUDIOS.NAME.likeIgnoreCase(pattern, '\\'))
        );
    }

    private static Condition tagCondition(String pattern) {
        return DSL.exists(
                DSL.selectOne()
                        .from(TITLE_TAGS)
                        .innerJoin(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                        .where(TITLE_TAGS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(TAGS.BLOCKED.isFalse())
                        .and(TITLE_TAGS.VOTE_SCORE.ge(0))
                        .and(TAGS.LABEL.likeIgnoreCase(pattern, '\\')
                                .or(TAGS.SLUG.likeIgnoreCase(pattern, '\\')))
        );
    }

    private static Condition providerCondition(String pattern, RegionCode region) {
        Condition regionCond = region == null
                ? DSL.trueCondition()
                : MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(region.value());
        return DSL.exists(
                DSL.selectOne()
                        .from(MEDIA_WATCH_PROVIDERS)
                        .innerJoin(WATCH_PROVIDERS)
                        .on(WATCH_PROVIDERS.TMDB_PROVIDER_ID.eq(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID))
                        .where(MEDIA_WATCH_PROVIDERS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
                        .and(regionCond)
                        .and(WATCH_PROVIDERS.NAME.likeIgnoreCase(pattern, '\\'))
        );
    }

    private static Condition compareDecimal(
            Field<BigDecimal> field,
            ComparisonOperator op,
            BigDecimal target
    ) {
        return field.isNotNull().and(switch (op) {
            case GT -> field.gt(target);
            case GTE -> field.ge(target);
            case LT -> field.lt(target);
            case LTE -> field.le(target);
            case EQ -> field.eq(target);
            case NEQ -> field.ne(target);
        });
    }

    private static Condition compareNumber(
            Field<? extends Number> field,
            ComparisonOperator op,
            double target
    ) {
        Field<Double> asDouble = field.cast(Double.class);
        return field.isNotNull().and(switch (op) {
            case GT -> asDouble.gt(target);
            case GTE -> asDouble.ge(target);
            case LT -> asDouble.lt(target);
            case LTE -> asDouble.le(target);
            case EQ -> asDouble.eq(target);
            case NEQ -> asDouble.ne(target);
        });
    }
}
