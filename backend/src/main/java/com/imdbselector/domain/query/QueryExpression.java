package com.imdbselector.domain.query;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.util.Locale;
import java.util.Objects;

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
                QueryExpression.SubscriptionMatch {

    boolean evaluate(MediaItem item, boolean seen);

    default boolean evaluate(MediaItem item, boolean seen, ScoreSourcePreference preference) {
        return evaluate(item, seen);
    }

    default boolean evaluate(MediaItem item, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
        return evaluate(item, seen, preference);
    }

    default boolean evaluate(
            MediaItem item,
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference preference
    ) {
        return evaluate(item, seen, inProgress, preference);
    }

    default boolean evaluate(
            MediaItem item,
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference preference,
            MediaFilterSignals signals
    ) {
        return evaluate(item, seen, inProgress, rated, preference);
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

    record And(QueryExpression left, QueryExpression right) implements QueryExpression {
        public And {
            Objects.requireNonNull(left, "left must not be null");
            Objects.requireNonNull(right, "right must not be null");
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen) {
            return left.evaluate(item, seen) && right.evaluate(item, seen);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, ScoreSourcePreference preference) {
            return left.evaluate(item, seen, preference) && right.evaluate(item, seen, preference);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
            return left.evaluate(item, seen, inProgress, preference)
                    && right.evaluate(item, seen, inProgress, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference
        ) {
            return left.evaluate(item, seen, inProgress, rated, preference)
                    && right.evaluate(item, seen, inProgress, rated, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            return left.evaluate(item, seen, inProgress, rated, preference, signals)
                    && right.evaluate(item, seen, inProgress, rated, preference, signals);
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
        public boolean evaluate(MediaItem item, boolean seen) {
            return left.evaluate(item, seen) || right.evaluate(item, seen);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, ScoreSourcePreference preference) {
            return left.evaluate(item, seen, preference) || right.evaluate(item, seen, preference);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
            return left.evaluate(item, seen, inProgress, preference)
                    || right.evaluate(item, seen, inProgress, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference
        ) {
            return left.evaluate(item, seen, inProgress, rated, preference)
                    || right.evaluate(item, seen, inProgress, rated, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            return left.evaluate(item, seen, inProgress, rated, preference, signals)
                    || right.evaluate(item, seen, inProgress, rated, preference, signals);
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
        public boolean evaluate(MediaItem item, boolean seen) {
            return !operand.evaluate(item, seen);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, ScoreSourcePreference preference) {
            return !operand.evaluate(item, seen, preference);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
            return !operand.evaluate(item, seen, inProgress, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference
        ) {
            return !operand.evaluate(item, seen, inProgress, rated, preference);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            return !operand.evaluate(item, seen, inProgress, rated, preference, signals);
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
        public boolean evaluate(MediaItem item, boolean seen) {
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
        public boolean evaluate(MediaItem item, boolean seen) {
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
        public boolean evaluate(MediaItem item, boolean seen) {
            return evaluate(item, seen, ScoreSourcePreference.OMDB);
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, ScoreSourcePreference preference) {
            ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
            return switch (field) {
                case RATING -> item.rating(effectivePreference) != null
                        && operator.test(item.rating(effectivePreference).value().doubleValue(), target);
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
                case VOTES -> item.numVotes(effectivePreference) != null
                        && operator.test(item.numVotes(effectivePreference), target);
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
        public boolean evaluate(MediaItem item, boolean seen) {
            return evaluate(item, seen, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            MediaFilterSignals effectiveSignals = signals == null ? MediaFilterSignals.EMPTY : signals;
            return switch (field) {
                case TITLE -> containsIgnoreCase(item.title(), lowerNeedle)
                        || containsIgnoreCase(item.originalTitle(), lowerNeedle);
                case DIRECTOR -> containsIgnoreCase(item.director(), lowerNeedle)
                        || MediaFilterSignals.containsSubstr(effectiveSignals.directorsLower(), lowerNeedle);
                case KEYWORD -> containsIgnoreCase(item.title(), lowerNeedle)
                        || containsIgnoreCase(item.originalTitle(), lowerNeedle)
                        || containsIgnoreCase(item.director(), lowerNeedle)
                        || containsIgnoreCase(item.tagline(), lowerNeedle)
                        || containsIgnoreCase(item.awardsText(), lowerNeedle)
                        || effectiveSignals.matchesUnifiedKeyword(lowerNeedle);
                case PERSON -> containsIgnoreCase(item.director(), lowerNeedle)
                        || MediaFilterSignals.containsSubstr(effectiveSignals.creditedPeopleLower(), lowerNeedle);
                case ACTOR -> MediaFilterSignals.containsSubstr(effectiveSignals.actorsLower(), lowerNeedle);
                case WRITER -> MediaFilterSignals.containsSubstr(effectiveSignals.writersLower(), lowerNeedle);
                case COMPOSER -> MediaFilterSignals.containsSubstr(effectiveSignals.composersLower(), lowerNeedle);
                case CINEMATOGRAPHER -> MediaFilterSignals.containsSubstr(effectiveSignals.cinematographersLower(), lowerNeedle);
                case CREATOR -> MediaFilterSignals.containsSubstr(effectiveSignals.creatorsLower(), lowerNeedle);
                case STUDIO -> MediaFilterSignals.containsSubstr(effectiveSignals.studiosLower(), lowerNeedle);
                case TAG -> MediaFilterSignals.containsSubstr(effectiveSignals.tagsLower(), lowerNeedle);
                case PROVIDER -> MediaFilterSignals.containsSubstr(effectiveSignals.providerNamesLower(), lowerNeedle);
                case COUNTRY -> containsIgnoreCase(item.originCountry(), lowerNeedle);
                case LANGUAGE -> containsIgnoreCase(item.originalLanguage(), lowerNeedle);
                case CERTIFICATION -> matchesCertification(item.rated(), lowerNeedle);
                case SERIES_STATUS -> item.seriesRun() != null
                        && containsIgnoreCase(item.seriesRun().status(), lowerNeedle);
                case AWARDS -> containsIgnoreCase(item.awardsText(), lowerNeedle);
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
        public boolean evaluate(MediaItem item, boolean seen) {
            return seen == expectedSeen;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record StartedMatch(boolean expectedStarted) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, boolean seen) {
            return !expectedStarted;
        }

        @Override
        public boolean evaluate(MediaItem item, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
            return inProgress == expectedStarted;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record RatedMatch(boolean expectedRated) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, boolean seen) {
            return !expectedRated;
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference
        ) {
            return rated == expectedRated;
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record SequelMatch(boolean expectedSequel) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, boolean seen) {
            return evaluate(item, seen, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY);
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            boolean isSequel = item.franchise() != null && item.franchise().isSequel();
            if (expectedSequel) {
                return isSequel;
            }
            MediaFilterSignals effectiveSignals = signals == null ? MediaFilterSignals.EMPTY : signals;
            return !isSequel || effectiveSignals.previousPartSeen();
        }

        @Override
        public int cost() {
            return 1;
        }
    }

    record SubscriptionMatch(boolean expectedOnSubscription) implements QueryExpression {
        @Override
        public boolean evaluate(MediaItem item, boolean seen) {
            return !expectedOnSubscription;
        }

        @Override
        public boolean evaluate(
                MediaItem item,
                boolean seen,
                boolean inProgress,
                boolean rated,
                ScoreSourcePreference preference,
                MediaFilterSignals signals
        ) {
            boolean onSub = signals != null && !signals.regionOffers().isEmpty();
            return onSub == expectedOnSubscription;
        }

        @Override
        public int cost() {
            return 5;
        }
    }
}
