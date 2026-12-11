package com.imdbselector.domain.query;

import com.imdbselector.domain.exception.InvalidQueryException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QueryParserAndEvaluatorTest {

    private static final MediaEvaluationContext UNSEEN_CTX = MediaEvaluationContext.anonymous();
    private static final MediaEvaluationContext SEEN_CTX = MediaEvaluationContext.of(
            true, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY);

    private final MediaItem horrorDramaMovie = MediaItem.builder(MediaId.random(), "The Shining", MediaType.MOVIE)
            .imdbId(new ImdbId("tt0081505"))
            .originalTitle("The Shining")
            .director("Stanley Kubrick")
            .releaseYear(new ReleaseYear(1980))
            .imdbRating(Rating.of(8.4))
            .runtimeMinutes(146)
            .imdbVotes(1150000)
            .genres(Set.of(Genre.HORROR, Genre.DRAMA))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem horrorDramaRomanceMovie = MediaItem.builder(MediaId.random(), "Dracula", MediaType.MOVIE)
            .imdbId(new ImdbId("tt0103874"))
            .originalTitle("Bram Stoker's Dracula")
            .director("Francis Ford Coppola")
            .releaseYear(new ReleaseYear(1992))
            .imdbRating(Rating.of(7.4))
            .runtimeMinutes(128)
            .imdbVotes(235000)
            .genres(Set.of(Genre.HORROR, Genre.DRAMA, Genre.ROMANCE))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem tvSeries = MediaItem.builder(MediaId.random(), "Dark", MediaType.TV_SERIES)
            .imdbId(new ImdbId("tt5753856"))
            .originalTitle("Dark")
            .director("Baran bo Odar")
            .releaseYear(new ReleaseYear(2017))
            .imdbRating(Rating.of(8.7))
            .runtimeMinutes(60)
            .imdbVotes(460000)
            .genres(Set.of(Genre.SCI_FI, Genre.MYSTERY, Genre.DRAMA))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem foreignClassic = MediaItem.builder(MediaId.random(), "The Good, the Bad and the Ugly", MediaType.MOVIE)
            .imdbId(new ImdbId("tt0060196"))
            .originalTitle("Il buono, il brutto, il cattivo")
            .director("Sergio Leone")
            .releaseYear(new ReleaseYear(1966))
            .imdbRating(Rating.of(8.8))
            .runtimeMinutes(178)
            .imdbVotes(907647)
            .genres(Set.of(Genre.ADVENTURE, Genre.DRAMA, Genre.WESTERN))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem missingMetadataShort = MediaItem.builder(MediaId.random(), "Mystery Reel", MediaType.SHORT)
            .imdbId(new ImdbId("tt9999999"))
            .genres(Set.of(Genre.SHORT))
            .source(MetadataSource.CSV)
            .build();

    @Test
    void parsesAndEvaluatesComplexNestedBooleanQuery() {
        QueryExpression expr = QueryParser.parse(
                "(Movie AND (Horror AND Drama) AND NOT Romance) OR TV Series"
        );

        assertThat(expr.evaluate(horrorDramaMovie, UNSEEN_CTX)).isTrue();
        assertThat(expr.evaluate(horrorDramaRomanceMovie, UNSEEN_CTX)).isFalse();
        assertThat(expr.evaluate(tvSeries, UNSEEN_CTX)).isTrue();
        assertThat(expr.evaluate(foreignClassic, UNSEEN_CTX)).isFalse();

        QueryExpression cinephileExpr = QueryParser.parse(
                "(Movie \u2227 (Horror \u2227 Drama) \u2227 \u00AC Romance) \u2228 TV Series"
        );
        assertThat(cinephileExpr.evaluate(horrorDramaMovie, UNSEEN_CTX)).isTrue();
        assertThat(cinephileExpr.evaluate(horrorDramaRomanceMovie, UNSEEN_CTX)).isFalse();
        assertThat(cinephileExpr.evaluate(tvSeries, UNSEEN_CTX)).isTrue();

        QueryExpression geekExpr = QueryParser.parse(
                "(Movie && (Horror && Drama) && !Romance) || TV Series"
        );
        assertThat(geekExpr.evaluate(horrorDramaMovie, UNSEEN_CTX)).isTrue();
        assertThat(geekExpr.evaluate(horrorDramaRomanceMovie, UNSEEN_CTX)).isFalse();
    }

    @Test
    void supportsAllNumericComparatorsAndNullSafety() {
        QueryExpression highRatedQuick = QueryParser.parse(
                "rating >= 8.4 AND runtime <= 150 AND year > 1979 AND votes != 0"
        );
        assertThat(highRatedQuick.evaluate(horrorDramaMovie, UNSEEN_CTX)).isTrue();
        assertThat(highRatedQuick.evaluate(foreignClassic, UNSEEN_CTX)).isFalse();
        assertThat(highRatedQuick.evaluate(missingMetadataShort, UNSEEN_CTX)).isFalse();

        QueryExpression exactEq = QueryParser.parse("year == 1966 AND rating = 8.8 AND runtime < 180");
        assertThat(exactEq.evaluate(foreignClassic, UNSEEN_CTX)).isTrue();
        assertThat(exactEq.evaluate(horrorDramaMovie, UNSEEN_CTX)).isFalse();
    }

    @Test
    void matchesOriginalTitleInTextQueryAndBasicKeywordFilter() {
        QueryExpression titleExpr = QueryParser.parse("title:\"il buono\"");
        assertThat(titleExpr.evaluate(foreignClassic, UNSEEN_CTX)).isTrue();
        assertThat(titleExpr.evaluate(horrorDramaMovie, UNSEEN_CTX)).isFalse();

        FilterCriteria keywordCriteria = FilterCriteria.builder().keywords(List.of("cattivo")).build();
        assertThat(foreignClassic.matches(keywordCriteria, UNSEEN_CTX)).isTrue();
    }

    @Test
    void supportsSeenAndUnseenPredicatesInQuery() {
        QueryExpression expr = QueryParser.parse("Movie AND unseen");
        Set<MediaId> seenIds = Set.of(horrorDramaMovie.id());

        List<MediaItem> result = Watchlist.filterItems(
                List.of(horrorDramaMovie, foreignClassic, tvSeries),
                FilterCriteria.builder().query("Movie AND unseen").build(),
                seenIds, Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of()
        );

        assertThat(expr.evaluate(horrorDramaMovie, SEEN_CTX)).isFalse();
        assertThat(expr.evaluate(foreignClassic, UNSEEN_CTX)).isTrue();
        assertThat(result).containsExactly(foreignClassic);
    }

    @Test
    void optimizesCostBasedChildOrderingAndDoubleNegation() {
        QueryExpression optimized = QueryParser.parse("title:\"Shining\" AND Movie");
        assertThat(optimized).isInstanceOf(QueryExpression.And.class);
        QueryExpression.And andNode = (QueryExpression.And) optimized;
        assertThat(andNode.left()).isInstanceOf(QueryExpression.MediaTypeMatch.class);
        assertThat(andNode.right()).isInstanceOf(QueryExpression.TextMatch.class);

        QueryExpression doubleNeg = QueryParser.parse("NOT NOT Horror");
        assertThat(doubleNeg).isEqualTo(new QueryExpression.GenreMatch(Genre.HORROR));
    }

    @Test
    void rejectsMalformedOrAbusiveQueries() {
        assertThatThrownBy(() -> QueryParser.parse("(Movie AND Horror"))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessageContaining(")");

        assertThatThrownBy(() -> QueryParser.parse("Movie AND genre:UnknownGenreXYZ"))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessageContaining("UnknownGenreXYZ");

        assertThatThrownBy(() -> QueryParser.parse("(((((((((((Movie)))))))))))"))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessageContaining("depth");

        String huge = "Movie OR ".repeat(60) + "Horror";
        assertThatThrownBy(() -> QueryParser.parse(huge))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessageContaining("token limit");

        String tooManyPredicates = "a OR ".repeat(51) + "b";
        assertThatThrownBy(() -> QueryParser.parse(tooManyPredicates))
                .isInstanceOf(InvalidQueryException.class);
    }

    @Test
    void parsesBareTermsAsUnifiedKeywordsAndSupportsF20Fields() {
        QueryExpression bare = QueryParser.parse("Horror AND \"stanley kubrick\"");
        assertThat(bare).isInstanceOf(QueryExpression.And.class);
        QueryExpression.And andNode = (QueryExpression.And) bare;
        assertThat(andNode.left()).isEqualTo(new QueryExpression.GenreMatch(Genre.HORROR));
        assertThat(andNode.right()).isEqualTo(
                new QueryExpression.TextMatch(com.imdbselector.domain.query.TextField.KEYWORD, "stanley kubrick"));

        assertThat(QueryParser.parse("cert:Unrated")).isEqualTo(
                new QueryExpression.TextMatch(com.imdbselector.domain.query.TextField.CERTIFICATION, "Unrated"));
        assertThat(QueryParser.parse("rated")).isEqualTo(new QueryExpression.RatedMatch(true));
        assertThat(QueryParser.parse("no_sequels")).isEqualTo(new QueryExpression.SequelMatch(false));
        assertThat(QueryParser.parse("subscriptions")).isEqualTo(new QueryExpression.SubscriptionMatch(true));
        assertThat(QueryParser.parse("rt >= 90 AND seasons >= 2")).isInstanceOf(QueryExpression.And.class);
    }

    @Test
    void rejectsInvertedNumericRangeBoundsInFilterCriteria() {
        assertThatThrownBy(() -> FilterCriteria.builder().minRuntime(150).maxRuntime(90).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("minRuntime");

        assertThatThrownBy(() -> FilterCriteria.builder().minVotes(50000).maxVotes(1000).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("minVotes");
    }

    @Test
    void evaluatesStartedKeywordAndStartedOnlyCriteria() {
        List<MediaItem> all = List.of(horrorDramaMovie, tvSeries);
        Set<MediaId> seenIds = Set.of(horrorDramaMovie.id());
        Set<MediaId> inProgressIds = Set.of(tvSeries.id());

        FilterCriteria startedQuery = FilterCriteria.builder().query("TV Series AND started").build();
        assertThat(Watchlist.filterItems(
                all, startedQuery, seenIds, inProgressIds, Set.of(), ScoreSourcePreference.OMDB, Map.of()))
                .containsExactly(tvSeries);

        FilterCriteria notStartedQuery = FilterCriteria.builder().query("NOT started").build();
        assertThat(Watchlist.filterItems(
                all, notStartedQuery, seenIds, inProgressIds, Set.of(), ScoreSourcePreference.OMDB, Map.of()))
                .containsExactly(horrorDramaMovie);

        FilterCriteria startedOnly = FilterCriteria.builder().excludeSeen(true).startedOnly(true).build();
        assertThat(Watchlist.filterItems(
                all, startedOnly, seenIds, inProgressIds, Set.of(), ScoreSourcePreference.OMDB, Map.of()))
                .containsExactly(tvSeries);
        assertThat(Watchlist.filterItems(
                all, startedOnly.forGuest(), Set.of(), Set.of(), Set.of(), ScoreSourcePreference.OMDB, Map.of()))
                .containsExactlyInAnyOrder(horrorDramaMovie, tvSeries);
    }
}
