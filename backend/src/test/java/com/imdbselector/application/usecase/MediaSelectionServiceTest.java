package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.selection.SelectionResult;
import com.imdbselector.domain.model.CinemaRoulette;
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
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MediaSelectionServiceTest {

    @Test
    void selectsUnseenItemAndPersistsLastGeneratedOnUser() {
        MediaItem item1 = new MediaItem(MediaId.random(), new ImdbId("tt0111161"), "Shawshank", "Darabont",
                new ReleaseYear(1994), Rating.of(9.3), MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        MediaItem item2 = new MediaItem(MediaId.random(), new ImdbId("tt0068646"), "Godfather", "Coppola",
                new ReleaseYear(1972), Rating.of(9.2), MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV);

        User user = User.create("Nil");
        user.markAsSeen(item1.id());
        Watchlist watchlist = Watchlist.create(user.id(), "Favorites", List.of(item1.id(), item2.id()));

        InMemoryUserRepository userRepo = new InMemoryUserRepository(user);
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository(watchlist);
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository(List.of(item1, item2));
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();

        Instant fixedNow = Instant.parse("2026-11-26T12:00:00Z");
        SelectRandomMediaUseCase useCase = new SelectRandomMediaUseCase(
                wlRepo, subRepo, mediaRepo, userRepo, new NoopTransactionPort(),
                new CinemaRoulette(new Random(1)),
                Clock.fixed(fixedNow, ZoneOffset.UTC));

        FilterCriteria criteria = new FilterCriteria(null, null, null, null, Set.of(), Set.of(), List.of(), true);
        MediaItem picked = useCase.execute(watchlist.id(), user.id(), criteria);

        assertThat(picked).isEqualTo(item2);
        User updatedUser = userRepo.findById(user.id()).orElseThrow();
        assertThat(updatedUser.lastGeneratedMediaId()).isEqualTo(item2.id());
        assertThat(updatedUser.lastGeneratedAt()).isEqualTo(fixedNow);
    }

    @Test
    void returnsDistinctRandomReelCandidatesFromEligiblePool() {
        List<MediaItem> pool = List.of(
                new MediaItem(MediaId.random(), new ImdbId("tt0000001"), "One", "D1", null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV),
                new MediaItem(MediaId.random(), new ImdbId("tt0000002"), "Two", "D2", null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV),
                new MediaItem(MediaId.random(), new ImdbId("tt0000003"), "Three", "D3", null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV),
                new MediaItem(MediaId.random(), new ImdbId("tt0000004"), "Four", "D4", null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV)
        );
        User user = User.create("Nil");
        Watchlist watchlist = Watchlist.create(user.id(), "All", pool.stream().map(MediaItem::id).toList());
        SelectRandomMediaUseCase useCase = new SelectRandomMediaUseCase(
                new InMemoryWatchlistRepository(watchlist),
                new InMemoryWatchlistSubscriptionRepository(),
                new InMemoryMediaItemRepository(pool),
                new InMemoryUserRepository(user),
                new NoopTransactionPort(),
                new CinemaRoulette(new Random(7)),
                Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC));

        SelectionResult result = useCase.executeWithReel(watchlist.id(), user.id(), FilterCriteria.unfiltered());

        assertThat(result.picked()).isIn(pool);
        assertThat(result.reelCandidates()).hasSize(3);
        assertThat(result.reelCandidates()).doesNotContain(result.picked());
        assertThat(result.reelCandidates()).doesNotHaveDuplicates();
    }
}
