package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.InvalidQueryException;
import com.imdbselector.domain.query.QueryExpression;
import com.imdbselector.domain.query.QueryParser;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveWatchlistDomainTest {
    private static final Instant T0 = Instant.parse("2026-12-20T12:00:00Z");

    private final MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
            .imdbId(new ImdbId("tt0133093"))
            .originalTitle("The Matrix")
            .director("Wachowski")
            .releaseYear(new ReleaseYear(1999))
            .imdbRating(Rating.of(8.7))
            .rated("R")
            .genres(Set.of(Genre.SCI_FI, Genre.ACTION))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem shining = MediaItem.builder(MediaId.random(), "The Shining", MediaType.MOVIE)
            .imdbId(new ImdbId("tt0081505"))
            .originalTitle("The Shining")
            .director("Stanley Kubrick")
            .releaseYear(new ReleaseYear(1980))
            .imdbRating(Rating.of(8.4))
            .rated("R")
            .genres(Set.of(Genre.HORROR, Genre.DRAMA))
            .source(MetadataSource.CSV)
            .build();

    private final MediaItem dune = MediaItem.builder(MediaId.random(), "Dune", MediaType.MOVIE)
            .imdbId(new ImdbId("tt1160419"))
            .originalTitle("Dune")
            .director("Denis Villeneuve")
            .releaseYear(new ReleaseYear(2021))
            .imdbRating(Rating.of(8.0))
            .rated("PG-13")
            .genres(Set.of(Genre.SCI_FI, Genre.ADVENTURE))
            .source(MetadataSource.CSV)
            .build();

    @Test
    void validatesLiveWatchlistDefinitionSourceBoundsAndDistinctness() {
        LiveWatchlistSource s1 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s2 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s3 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s4 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s5 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s6 = new LiveWatchlistSource.Persisted(WatchlistId.random());

        LiveWatchlistDefinition fiveUnion = new LiveWatchlistDefinition(
                LiveWatchlistOperator.UNION, List.of(s1, s2, s3, s4, s5));
        assertThat(fiveUnion.sources()).hasSize(5);

        assertThatThrownBy(() -> new LiveWatchlistDefinition(LiveWatchlistOperator.UNION, List.of(s1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LiveWatchlistDefinition(LiveWatchlistOperator.UNION, List.of(s1, s1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LiveWatchlistDefinition(
                LiveWatchlistOperator.INTERSECTION, List.of(s1, s2, s3, s4, s5, s6)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LiveWatchlistDefinition(
                LiveWatchlistOperator.DIFFERENCE, List.of(s1, s2, s3)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolvesLiveMediaIdsWithFailClosedIntersectionDifferenceAndGracefulUnion() {
        LiveWatchlistSource s1 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s2 = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource s3 = new LiveWatchlistSource.Persisted(WatchlistId.random());

        LiveWatchlistDefinition unionDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.UNION, List.of(s1, s2, s3));
        Watchlist unionWatchlist = Watchlist.createLiveLinked(
                UserId.random(), "Union", unionDef, WatchlistVisibility.PRIVATE, T0);
        List<MediaId> unionResult = unionWatchlist.resolveLiveMediaIds(
                List.of(
                        java.util.Optional.of(List.of(matrix.id(), shining.id())),
                        java.util.Optional.empty(),
                        java.util.Optional.of(List.of(shining.id(), dune.id()))
                )
        );
        assertThat(unionResult).containsExactly(matrix.id(), shining.id(), dune.id());

        LiveWatchlistDefinition intersectDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.INTERSECTION, List.of(s1, s2));
        Watchlist intersectWatchlist = Watchlist.createLiveLinked(
                UserId.random(), "Intersect", intersectDef, WatchlistVisibility.PRIVATE, T0);
        assertThat(intersectWatchlist.resolveLiveMediaIds(
                List.of(
                        java.util.Optional.of(List.of(matrix.id(), shining.id())),
                        java.util.Optional.of(List.of(shining.id(), dune.id()))
                )
        )).containsExactly(shining.id());
        assertThat(intersectWatchlist.resolveLiveMediaIds(
                List.of(
                        java.util.Optional.of(List.of(matrix.id(), shining.id())),
                        java.util.Optional.empty()
                )
        )).isEmpty();

        LiveWatchlistDefinition diffDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.DIFFERENCE, List.of(s1, s2));
        Watchlist diffWatchlist = Watchlist.createLiveLinked(
                UserId.random(), "Diff", diffDef, WatchlistVisibility.PRIVATE, T0);
        assertThat(diffWatchlist.resolveLiveMediaIds(
                List.of(
                        java.util.Optional.of(List.of(matrix.id(), shining.id())),
                        java.util.Optional.of(List.of(shining.id(), dune.id()))
                )
        )).containsExactly(matrix.id());
        assertThat(diffWatchlist.resolveLiveMediaIds(
                List.of(
                        java.util.Optional.of(List.of(matrix.id(), shining.id())),
                        java.util.Optional.empty()
                )
        )).isEmpty();
    }

    @Test
    void enforcesReadOnlyAndVirtualSourcePrivateVisibilityInvariantsOnLiveWatchlist() {
        UserId ownerId = UserId.random();
        UserId editorFriendId = UserId.random();
        LiveWatchlistSource persisted = new LiveWatchlistSource.Persisted(WatchlistId.random());
        LiveWatchlistSource virtualSeen = new LiveWatchlistSource.Virtual(VirtualWatchlistKind.SEEN);

        LiveWatchlistDefinition virtualDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.DIFFERENCE, List.of(persisted, virtualSeen));
        Watchlist liveWithVirtual = Watchlist.createLiveLinked(
                ownerId, "Unseen Queue", virtualDef, WatchlistVisibility.PRIVATE, T0);

        assertThat(liveWithVirtual.isLiveLinked()).isTrue();
        assertThat(liveWithVirtual.canBeEditedBy(ownerId, false, null)).isFalse();
        assertThat(liveWithVirtual.canBeEditedBy(editorFriendId, true, WatchlistShareRole.EDITOR)).isFalse();
        assertThat(liveWithVirtual.canBeDirectlySharedBy(ownerId)).isFalse();

        assertThatThrownBy(() -> liveWithVirtual.changeVisibility(WatchlistVisibility.PUBLIC, "CODE123", T0))
                .isInstanceOf(com.imdbselector.domain.exception.ForbiddenException.class);
        assertThatThrownBy(() -> liveWithVirtual.changeVisibility(WatchlistVisibility.FRIENDS, null, T0))
                .isInstanceOf(com.imdbselector.domain.exception.ForbiddenException.class);
        assertThatThrownBy(() -> liveWithVirtual.addItem(matrix.id(), T0))
                .isInstanceOf(com.imdbselector.domain.exception.ForbiddenException.class);

        LiveWatchlistDefinition persistedOnly = new LiveWatchlistDefinition(
                LiveWatchlistOperator.UNION,
                List.of(persisted, new LiveWatchlistSource.Persisted(WatchlistId.random())));
        Watchlist livePersisted = Watchlist.createLiveLinked(
                ownerId, "All Sci-Fi", persistedOnly, WatchlistVisibility.PUBLIC, T0);
        assertThat(livePersisted.visibility()).isEqualTo(WatchlistVisibility.PUBLIC);
        assertThat(livePersisted.canBeDirectlySharedBy(ownerId)).isTrue();
        assertThat(livePersisted.canBeEditedBy(ownerId, false, null)).isFalse();
    }

    @Test
    void parsesUnaryMinusAndListPredicatesWithoutBreakingHyphenatedTokens() {
        QueryExpression listAndNot = QueryParser.parse(
                "list:\"Sci-Fi Classics\" AND -list:Horror AND Sci-Fi AND cert:PG-13 AND -Drama");
        assertThat(listAndNot.extractListRefs()).containsExactly("Sci-Fi Classics", "Horror");

        Map<String, Set<MediaId>> resolvedLists = Map.of(
                MediaEvaluationContext.normalizeListRefKey("Sci-Fi Classics"), Set.of(matrix.id(), dune.id()),
                MediaEvaluationContext.normalizeListRefKey("Horror"), Set.of(shining.id(), matrix.id())
        );
        MediaEvaluationContext ctx = MediaEvaluationContext.of(
                false, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY, resolvedLists);

        assertThat(listAndNot.evaluate(dune, ctx)).isTrue();
        assertThat(listAndNot.evaluate(matrix, ctx)).isFalse();
        assertThat(listAndNot.evaluate(shining, ctx)).isFalse();

        QueryExpression aliases = QueryParser.parse(
                "(watchlist:Favorites OR in_list:in-progress) AND imdb-rating >= 8.0");
        assertThat(aliases.extractListRefs()).containsExactly("Favorites", "in-progress");

        assertThatThrownBy(() -> QueryParser.parse("list:"))
                .isInstanceOf(InvalidQueryException.class);
        assertThatThrownBy(() -> QueryParser.parse("-"))
                .isInstanceOf(InvalidQueryException.class);
    }

    @Test
    void filtersWatchlistItemsUsingIncludeListsAndExcludeLists() {
        Map<String, Set<MediaId>> resolvedLists = Map.of(
                MediaEvaluationContext.normalizeListRefKey("List A"), Set.of(matrix.id(), shining.id()),
                MediaEvaluationContext.normalizeListRefKey("List B"), Set.of(dune.id()),
                MediaEvaluationContext.normalizeListRefKey("Skip"), Set.of(shining.id())
        );
        FilterCriteria criteria = FilterCriteria.builder()
                .includeLists(Set.of("List A", "List B"))
                .excludeLists(Set.of("Skip"))
                .build();

        List<MediaItem> filtered = Watchlist.filterItems(
                List.of(matrix, shining, dune),
                criteria,
                Set.of(),
                Set.of(),
                Set.of(),
                ScoreSourcePreference.OMDB,
                Map.of(),
                resolvedLists
        );
        assertThat(filtered).extracting(MediaItem::id).containsExactly(matrix.id(), dune.id());
    }
}
