package com.imdbselector.domain;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.query.QueryExpression;
import com.imdbselector.domain.query.QueryParser;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReviewDomainTest {
    @Test
    void ratingOfOneDecimalAllowsZeroPointOneStepsAndRejectsTwoDecimals() {
        assertEquals(new BigDecimal("8.7"), Rating.ofOneDecimal(new BigDecimal("8.7")).value());
        assertEquals(new BigDecimal("0.0"), Rating.ofOneDecimal(BigDecimal.ZERO).value());
        assertEquals(new BigDecimal("10.0"), Rating.ofOneDecimal(BigDecimal.TEN).value());

        assertThrows(IllegalArgumentException.class, () -> Rating.ofOneDecimal(new BigDecimal("8.25")));
        assertThrows(IllegalArgumentException.class, () -> Rating.ofOneDecimal(new BigDecimal("-0.1")));
        assertThrows(IllegalArgumentException.class, () -> Rating.ofOneDecimal(new BigDecimal("10.1")));
    }

    @Test
    void reviewTextTrimsAndEnforcesMaxLength() {
        assertNull(ReviewText.ofNullable("   "));
        assertEquals("Great film", ReviewText.ofNullable("  Great film  ").value());

        String maxLen = "a".repeat(10_000);
        assertEquals(10_000, new ReviewText(maxLen).value().length());

        String tooLong = "a".repeat(10_001);
        assertThrows(IllegalArgumentException.class, () -> new ReviewText(tooLong));
    }

    @Test
    void scoreSourceAndrollingFallsBackToTmdbThenImdb() {
        MediaItem withApp = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .tmdbId(278L)
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of(9.3))
                .imdbVotes(2_900_000)
                .tmdbRating(Rating.of(8.7))
                .tmdbVotes(26_000)
                .rtCriticScore(91)
                .metacriticScore(82)
                .runtimeMinutes(142)
                .originalLanguage("en")
                .originCountry("US")
                .rated("R")
                .overview("Overview")
                .source(MetadataSource.CSV)
                .appRating(new BigDecimal("9.15"))
                .appRatingCount(12)
                .build();
        assertEquals(new BigDecimal("9.15"), withApp.rating(ScoreSourcePreference.ANDROLLING).value());
        assertEquals(12, withApp.numVotes(ScoreSourcePreference.ANDROLLING));

        MediaItem withoutApp = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .tmdbId(278L)
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of(9.3))
                .imdbVotes(2_900_000)
                .tmdbRating(Rating.of(8.7))
                .tmdbVotes(26_000)
                .rtCriticScore(91)
                .metacriticScore(82)
                .runtimeMinutes(142)
                .originalLanguage("en")
                .originCountry("US")
                .rated("R")
                .overview("Overview")
                .source(MetadataSource.CSV)
                .build();
        assertEquals(new BigDecimal("8.7"), withoutApp.rating(ScoreSourcePreference.ANDROLLING).value());
        assertEquals(26_000, withoutApp.numVotes(ScoreSourcePreference.ANDROLLING));
        assertEquals(ScoreSourcePreference.ANDROLLING, ScoreSourcePreference.fromString("androlling"));
        assertEquals(SortBy.MY_RATING, SortBy.fromString("my_rating"));
        assertEquals(SortBy.WATCHED_AT, SortBy.fromString("watched_at"));
        assertEquals(SortBy.APP_RATING, SortBy.fromString("app_rating"));

        QueryExpression ratedExpr = QueryParser.parse("rated");
        QueryExpression notRatedExpr = QueryParser.parse("NOT rated");
        MediaEvaluationContext ratedCtx = MediaEvaluationContext.of(
                true, false, true, ScoreSourcePreference.ANDROLLING, MediaFilterSignals.EMPTY);
        MediaEvaluationContext unratedCtx = MediaEvaluationContext.of(
                true, false, false, ScoreSourcePreference.ANDROLLING, MediaFilterSignals.EMPTY);
        assertEquals(true, ratedExpr.evaluate(withApp, ratedCtx));
        assertEquals(false, ratedExpr.evaluate(withApp, unratedCtx));
        assertEquals(true, notRatedExpr.evaluate(withApp, unratedCtx));
        assertEquals(false, notRatedExpr.evaluate(withApp, ratedCtx));
    }
}
