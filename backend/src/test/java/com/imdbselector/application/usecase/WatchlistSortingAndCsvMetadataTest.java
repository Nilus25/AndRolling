package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistSortingAndCsvMetadataTest {

    @Test
    void parsesRuntimeNumVotesAndOriginalTitleFromImdbCsv() {
        String csv = """
                Position,Const,Created,Modified,Description,Title,Original Title,URL,Title Type,IMDb Rating,Runtime (mins),Year,Genres,Num Votes,Release Date,Directors,Your Rating,Date Rated
                1,tt0060196,2019-12-27,2019-12-27,,"The Good, the Bad and the Ugly","Il buono, il brutto, il cattivo",https://www.imdb.com/title/tt0060196/,Movie,8.8,178,1966,"Adventure, Drama, Western",907647,1967-12-29,"Sergio Leone",,
                2,tt9999999,2020-01-01,2020-01-01,,"Mystery Short","",https://www.imdb.com/title/tt9999999/,Short,,,,Drama,,,,,
                """;
        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        List<MediaItem> parsed = parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(parsed).hasSize(2);
        MediaItem classic = parsed.get(0);
        assertThat(classic.originalTitle()).isEqualTo("Il buono, il brutto, il cattivo");
        assertThat(classic.runtimeMinutes()).isEqualTo(178);
        assertThat(classic.numVotes()).isEqualTo(907647);

        MediaItem sparse = parsed.get(1);
        assertThat(sparse.originalTitle()).isNull();
        assertThat(sparse.runtimeMinutes()).isNull();
        assertThat(sparse.numVotes()).isNull();
    }

    @Test
    void sortsItemsByRuntimeVotesAndUnseenWithNullsLastAndHandlesHugePageIndex() {
        User user = User.register("Nil", "hash");
        MediaItem longMovie = new MediaItem(
                MediaId.random(), new ImdbId("tt0000001"), "Alpha", null, "Dir A",
                new ReleaseYear(2000), Rating.of(8.5), 180, 500000,
                MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV
        );
        MediaItem shortMovie = new MediaItem(
                MediaId.random(), new ImdbId("tt0000002"), "Beta", null, "Dir B",
                new ReleaseYear(2020), Rating.of(7.5), 85, 120000,
                MediaType.MOVIE, null, Set.of(Genre.COMEDY), MetadataSource.CSV
        );
        MediaItem unknownRuntime = new MediaItem(
                MediaId.random(), new ImdbId("tt0000003"), "Gamma", null, "Dir C",
                new ReleaseYear(1995), Rating.of(9.0), null, null,
                MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV
        );
        user.markAsSeen(longMovie.id());

        Watchlist watchlist = Watchlist.create(
                user.id(),
                "Main",
                List.of(longMovie.id(), shortMovie.id(), unknownRuntime.id())
        );

        GetWatchlistItemsUseCase useCase = new GetWatchlistItemsUseCase(
                new InMemoryWatchlistRepository(watchlist),
                new InMemoryWatchlistSubscriptionRepository(),
                new InMemoryMediaItemRepository(List.of(longMovie, shortMovie, unknownRuntime)),
                new InMemoryUserRepository(user)
        );

        List<WatchlistItemView> byRuntimeAsc = useCase.execute(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.RUNTIME, SortDirection.ASC);
        assertThat(byRuntimeAsc).extracting(v -> v.item().title())
                .containsExactly("Beta", "Alpha", "Gamma");

        List<WatchlistItemView> byVotesDesc = useCase.execute(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.VOTES, SortDirection.DESC);
        assertThat(byVotesDesc).extracting(v -> v.item().title())
                .containsExactly("Alpha", "Beta", "Gamma");

        List<WatchlistItemView> unseenFirst = useCase.execute(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.UNSEEN, SortDirection.DESC);
        assertThat(unseenFirst).extracting(v -> v.item().title())
                .containsExactly("Beta", "Gamma", "Alpha");

        PagedWatchlistItems page0 = useCase.executePaged(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC, 0, 2);
        assertThat(page0.items()).extracting(v -> v.item().title()).containsExactly("Gamma", "Alpha");
        assertThat(page0.totalItems()).isEqualTo(3);
        assertThat(page0.totalPages()).isEqualTo(2);
        assertThat(page0.hasMore()).isTrue();
        assertThat(page0.unseenCount()).isEqualTo(2);
        assertThat(page0.avgRating()).isEqualByComparingTo("8.3");
        assertThat(page0.topGenre()).isEqualTo("Drama");

        PagedWatchlistItems page1 = useCase.executePaged(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC, 1, 2);
        assertThat(page1.items()).extracting(v -> v.item().title()).containsExactly("Beta");
        assertThat(page1.hasMore()).isFalse();

        PagedWatchlistItems overflowPage = useCase.executePaged(
                user.id(), watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC, 100_000_000, 40);
        assertThat(overflowPage.items()).isEmpty();
        assertThat(overflowPage.hasMore()).isFalse();
    }
}
