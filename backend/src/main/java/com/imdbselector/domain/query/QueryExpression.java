package com.imdbselector.domain.query;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SignalFacet;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public sealed interface QueryExpression
        permits QueryExpression.And,
                QueryExpression.Or,
                QueryExpression.Not,
                QueryExpression.GenreMatch,
                QueryExpression.MediaTypeMatch,
                QueryExpression.NumericComparison,
                QueryExpression.TextMatch,
                QueryExpression.SeenMatch,
                QueryExpression.StartedMatch,
                QueryExpression.RatedMatch,
                QueryExpression.SequelMatch,
                QueryExpression.SubscriptionMatch,
                QueryExpression.ListMatch {

    boolean evaluate(MediaItem item, MediaEvaluationContext context);

    default Set<SignalFacet> requiredFacets() {
        return Set.of();
    }

    default Set<String> extractListRefs() {
        return Set.of();
    }

    int cost();

    static QueryExpression and(QueryExpression left, QueryExpression right) {
        Objects.requireNonNull(left, "left must not be null");
        Objects.requireNonNull(right, "right must not be null");
        if (left.cost() <= right.cost()) {
            return new And(left, right);
        }
        return new And(right, left);
    }

    static QueryExpression or(QueryExpression left, QueryExpression right) {
        Objects.requireNonNull(left, "left must not be null");
        Objects.requireNonNull(right, "right must not be null");
        if (left.cost() <= right.cost()) {
            return new Or(left, right);
        }
        return new Or(right, left);
    }

    static QueryExpression not(QueryExpression operand) {
        Objects.requireNonNull(operand, "operand must not be null");
        if (operand instanceof Not nested) {
            return nested.operand();
        }
        if (operand instanceof SeenMatch seenMatch) {
            return new SeenMatch(!seenMatch.expectedSeen());
        }
        if (operand instanceof StartedMatch startedMatch) {
            return new StartedMatch(!startedMatch.expectedStarted());
        }
        if (operand instanceof RatedMatch ratedMatch) {
            return new RatedMatch(!ratedMatch.expectedRated());
        }
        if (operand instanceof SequelMatch sequelMatch) {
            return new SequelMatch(!sequelMatch.expectedSequel());
        }
        if (operand instanceof SubscriptionMatch subscriptionMatch) {
            return new SubscriptionMatch(!subscriptionMatch.expectedOnSubscription());
        }
        return new Not(operand);
    }

    private static Set<SignalFacet> mergeFacets(Set<SignalFacet> left, Set<SignalFacet> right) {
        if (left.isEmpty()) {
            return right;
        }
        if (right.isEmpty()) {
            return left;
        }
        EnumSet<SignalFacet> combined = EnumSet.copyOf(left);
        combined.addAll(right);
        return Collections.unmodifiableSet(combined);
    }

    private static Set<String> mergeListRefs(Set<String> left, Set<String> right) {
        if (left.isEmpty()) {
            return right;
        }
        if (right.isEmpty()) {
            return left;
        }
        Set<String> combined = new LinkedHashSet<>(left);
        combined.addAll(right);
        return Collections.unmodifiableSet(combined);
    }

    record And(QueryExpression left, QueryExpression right) implements QueryExpression {
        public And {
            Objects.requireNonNull(left, "left must not be null");
            Objects.requireNonNull(right, "right must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return left.evaluate(item, context) && right.evaluate(item, context);
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return mergeFacets(left.requiredFacets(), right.requiredFacets());
        }

        @Override
        public Set<String> extractListRefs() {
            return mergeListRefs(left.extractListRefs(), right.extractListRefs());
        }

        @Override
        public int cost() {
            return left.cost() + right.cost();
        }
    }

    record Or(QueryExpression left, QueryExpression right) implements QueryExpression {
        public Or {
            Objects.requireNonNull(left, "left must not be null");
            Objects.requireNonNull(right, "right must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return left.evaluate(item, context) || right.evaluate(item, context);
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return mergeFacets(left.requiredFacets(), right.requiredFacets());
        }

        @Override
        public Set<String> extractListRefs() {
            return mergeListRefs(left.extractListRefs(), right.extractListRefs());
        }

        @Override
        public int cost() {
            return left.cost() + right.cost();
        }
    }

    record Not(QueryExpression operand) implements QueryExpression {
        public Not {
            Objects.requireNonNull(operand, "operand must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return !operand.evaluate(item, context);
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return operand.requiredFacets();
        }

        @Override
        public Set<String> extractListRefs() {
            return operand.extractListRefs();
        }

        @Override
        public int cost() {
            return 1 + operand.cost();
        }
    }

    record GenreMatch(Genre genre) implements QueryExpression {
        public GenreMatch {
            Objects.requireNonNull(genre, "genre must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return item.genres().contains(genre);
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record MediaTypeMatch(MediaType mediaType) implements QueryExpression {
        public MediaTypeMatch {
            Objects.requireNonNull(mediaType, "mediaType must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return item.mediaType() == mediaType;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record NumericComparison(NumericField field, ComparisonOperator operator, double target) implements QueryExpression {
        public NumericComparison {
            Objects.requireNonNull(field, "field must not be null");
            Objects.requireNonNull(operator, "operator must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            ScoreSourcePreference preference = context.scorePreference();
            return switch (field) {
                case RATING -> item.rating(preference) != null
                        && operator.test(item.rating(preference).value().doubleValue(), target);
                case IMDB_RATING -> item.imdbRating() != null
                        && operator.test(item.imdbRating().value().doubleValue(), target);
                case TMDB_RATING -> item.tmdbRating() != null
                        && operator.test(item.tmdbRating().value().doubleValue(), target);
                case RT_SCORE -> item.rtCriticScore() != null
                        && operator.test(item.rtCriticScore(), target);
                case MC_SCORE -> item.metacriticScore() != null
                        && operator.test(item.metacriticScore(), target);
                case APP_RATING -> item.appRating() != null
                        && item.appRatingCount() > 0
                        && operator.test(item.appRating().doubleValue(), target);
                case POPULARITY -> item.popularity() != null
                        && operator.test(item.popularity().doubleValue(), target);
                case YEAR -> item.releaseYear() != null && operator.test(item.releaseYear().value(), target);
                case RUNTIME -> item.runtimeMinutes() != null && operator.test(item.runtimeMinutes(), target);
                case VOTES -> item.numVotes(preference) != null
                        && operator.test(item.numVotes(preference), target);
                case IMDB_VOTES -> item.imdbVotes() != null
                        && operator.test(item.imdbVotes(), target);
                case TMDB_VOTES -> item.tmdbVotes() != null
                        && operator.test(item.tmdbVotes(), target);
                case SEASONS -> item.seriesRun() != null
                        && item.seriesRun().seasons() != null
                        && operator.test(item.seriesRun().seasons(), target);
                case EPISODES -> item.seriesRun() != null
                        && item.seriesRun().episodes() != null
                        && operator.test(item.seriesRun().episodes(), target);
            };
        }

        @Override
        public int cost() {
            return 2;
        }
    }

    record TextMatch(TextField field, String lowerNeedle) implements QueryExpression {
        public TextMatch {
            Objects.requireNonNull(field, "field must not be null");
            if (lowerNeedle == null || lowerNeedle.isBlank()) {
                throw new IllegalArgumentException("Text search needle must not be blank");
            }
            lowerNeedle = lowerNeedle.trim().toLowerCase(Locale.ROOT);
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            MediaFilterSignals signals = context.signals();
            return switch (field) {
                case TITLE -> containsIgnoreCase(item.title(), lowerNeedle)
                        || containsIgnoreCase(item.originalTitle(), lowerNeedle);
                case DIRECTOR -> containsIgnoreCase(item.director(), lowerNeedle)
                        || MediaFilterSignals.containsSubstr(signals.directorsLower(), lowerNeedle);
                case KEYWORD -> containsIgnoreCase(item.title(), lowerNeedle)
                        || containsIgnoreCase(item.originalTitle(), lowerNeedle)
                        || containsIgnoreCase(item.director(), lowerNeedle)
                        || containsIgnoreCase(item.tagline(), lowerNeedle)
                        || containsIgnoreCase(item.awardsText(), lowerNeedle)
                        || signals.matchesUnifiedKeyword(lowerNeedle);
                case PERSON -> containsIgnoreCase(item.director(), lowerNeedle)
                        || MediaFilterSignals.containsSubstr(signals.creditedPeopleLower(), lowerNeedle);
                case ACTOR -> MediaFilterSignals.containsSubstr(signals.actorsLower(), lowerNeedle);
                case WRITER -> MediaFilterSignals.containsSubstr(signals.writersLower(), lowerNeedle);
                case COMPOSER -> MediaFilterSignals.containsSubstr(signals.composersLower(), lowerNeedle);
                case CINEMATOGRAPHER -> MediaFilterSignals.containsSubstr(signals.cinematographersLower(), lowerNeedle);
                case CREATOR -> MediaFilterSignals.containsSubstr(signals.creatorsLower(), lowerNeedle);
                case STUDIO -> MediaFilterSignals.containsSubstr(signals.studiosLower(), lowerNeedle);
                case TAG -> MediaFilterSignals.containsSubstr(signals.tagsLower(), lowerNeedle);
                case PROVIDER -> MediaFilterSignals.containsSubstr(signals.providerNamesLower(), lowerNeedle);
                case COUNTRY -> containsIgnoreCase(item.originCountry(), lowerNeedle);
                case LANGUAGE -> containsIgnoreCase(item.originalLanguage(), lowerNeedle);
                case CERTIFICATION -> matchesCertification(item.rated(), lowerNeedle);
                case SERIES_STATUS -> item.seriesRun() != null
                        && containsIgnoreCase(item.seriesRun().status(), lowerNeedle);
                case AWARDS -> containsIgnoreCase(item.awardsText(), lowerNeedle);
            };
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return switch (field) {
                case KEYWORD -> Set.of(SignalFacet.PEOPLE, SignalFacet.STUDIOS, SignalFacet.TAGS);
                case DIRECTOR, PERSON, ACTOR, WRITER, COMPOSER, CINEMATOGRAPHER, CREATOR -> Set.of(SignalFacet.PEOPLE);
                case STUDIO -> Set.of(SignalFacet.STUDIOS);
                case TAG -> Set.of(SignalFacet.TAGS);
                case PROVIDER -> Set.of(SignalFacet.PROVIDER_NAMES);
                case TITLE, COUNTRY, LANGUAGE, CERTIFICATION, SERIES_STATUS, AWARDS -> Set.of();
            };
        }

        private static boolean matchesCertification(String rated, String lowerNeedle) {
            if ("unrated".equals(lowerNeedle)) {
                return rated == null || rated.isBlank() || "unrated".equalsIgnoreCase(rated) || "n/a".equalsIgnoreCase(rated);
            }
            return containsIgnoreCase(rated, lowerNeedle);
        }

        @Override
        public int cost() {
            return 10;
        }

        private static boolean containsIgnoreCase(String haystack, String lowerNeedle) {
            return haystack != null && !haystack.isEmpty() && haystack.toLowerCase(Locale.ROOT).contains(lowerNeedle);
        }
    }

    record SeenMatch(boolean expectedSeen) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return context.seen() == expectedSeen;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record StartedMatch(boolean expectedStarted) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return context.inProgress() == expectedStarted;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record RatedMatch(boolean expectedRated) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return context.rated() == expectedRated;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record SequelMatch(boolean expectedSequel) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            boolean isSequel = item.franchise() != null && item.franchise().isSequel();
            if (expectedSequel) {
                return isSequel;
            }
            return !isSequel || context.signals().previousPartSeen();
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return expectedSequel ? Set.of() : Set.of(SignalFacet.PREVIOUS_PART_SEEN);
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record SubscriptionMatch(boolean expectedOnSubscription) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            boolean onSub = !context.signals().regionOffers().isEmpty();
            return onSub == expectedOnSubscription;
        }

        @Override
        public Set<SignalFacet> requiredFacets() {
            return Set.of(SignalFacet.SUBSCRIPTION_OFFERS);
        }

        @Override
        public int cost() {
            return 5;
        }
    }

    record ListMatch(String rawRef) implements QueryExpression {
        public ListMatch {
            if (rawRef == null || rawRef.isBlank()) {
                throw new IllegalArgumentException("Watchlist reference must not be blank");
            }
            rawRef = rawRef.trim();
        }

        @Override
        public boolean evaluate(MediaItem item, MediaEvaluationContext context) {
            return context.isInResolvedList(rawRef, item.id());
        }

        @Override
        public Set<String> extractListRefs() {
            return Set.of(rawRef);
        }

        @Override
        public int cost() {
            return 4;
        }
    }
}
