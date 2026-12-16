package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistServiceTest {

    private static final String CSV_V1 = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,1994,Drama,Frank Darabont
            """;

    private static final String CSV_V2 = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0068646,The Godfather,https://www.imdb.com/title/tt0068646/,Movie,9.2,1972,"Crime, Drama",Francis Ford Coppola
            """;

    @Test
    void enforcesOwnershipSupportsSubscriptionsAndKeepsPrivateSubscriptionsDormant() {
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        User owner = User.create("Nil");
        User friend = User.create("Alex");
        userRepo.save(owner);
        userRepo.save(friend);

        Clock clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        ImportWatchlistUseCase importWatchlist = TestFixtures.importWatchlist(wlRepo, mediaRepo, csvParser, noopTx, clock);
        PreviewWatchlistUpdateUseCase previewUpdate = new PreviewWatchlistUpdateUseCase(wlRepo, mediaRepo, csvParser);
        UpdateWatchlistUseCase updateWatchlist = TestFixtures.updateWatchlist(wlRepo, mediaRepo, userRepo, csvParser, noopTx, clock);
        ChangeWatchlistVisibilityUseCase changeVisibility = new ChangeWatchlistVisibilityUseCase(wlRepo, noopTx, clock);
        SubscribeWatchlistUseCase subscribeWatchlist = new SubscribeWatchlistUseCase(wlRepo, subRepo);
        GetWatchlistItemsUseCase getWatchlistItems = TestFixtures.getWatchlistItems(wlRepo, subRepo, mediaRepo, userRepo);
        ListAccessibleWatchlistsUseCase listAccessible = new ListAccessibleWatchlistsUseCase(wlRepo, subRepo, userRepo);

        Watchlist created = importWatchlist.execute(owner.id(), "Classics", new ByteArrayInputStream(CSV_V1.getBytes(StandardCharsets.UTF_8)));
        MediaId shawshankId = mediaRepo.findByImdbId(new ImdbId("tt0111161")).orElseThrow().id();
        assertThat(created.mediaItemIds()).containsExactly(shawshankId);

        assertThatThrownBy(() -> importWatchlist.execute(owner.id(), "Classics", new ByteArrayInputStream(CSV_V1.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(DuplicateResourceException.class);

        assertThatThrownBy(() -> updateWatchlist.execute(friend.id(), created.id(), new ByteArrayInputStream(CSV_V2.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ForbiddenException.class);

        Watchlist updated = updateWatchlist.execute(owner.id(), created.id(), new ByteArrayInputStream(CSV_V2.getBytes(StandardCharsets.UTF_8)));
        MediaId godfatherId = mediaRepo.findByImdbId(new ImdbId("tt0068646")).orElseThrow().id();
        assertThat(updated.mediaItemIds()).containsExactly(godfatherId);

        Watchlist published = changeVisibility.execute(owner.id(), created.id(), WatchlistVisibility.PUBLIC);
        assertThat(published.shareCode()).hasSize(24);

        subscribeWatchlist.byShareCode(friend.id(), published.shareCode());
        List<WatchlistItemView> friendItems = getWatchlistItems.execute(friend.id(), created.id(), FilterCriteria.unfiltered());
        assertThat(friendItems).hasSize(1);
        assertThat(friendItems.get(0).item().title()).isEqualTo("The Godfather");
        assertThat(listAccessible.execute(friend.id())).hasSize(1);

        changeVisibility.execute(owner.id(), created.id(), WatchlistVisibility.PRIVATE);
        assertThat(listAccessible.execute(friend.id())).isEmpty();
        assertThatThrownBy(() -> getWatchlistItems.execute(friend.id(), created.id(), FilterCriteria.unfiltered()))
                .isInstanceOf(ForbiddenException.class);
        assertThat(subRepo.isSubscribed(friend.id(), created.id())).isTrue();

        changeVisibility.execute(owner.id(), created.id(), WatchlistVisibility.PUBLIC);
        assertThat(listAccessible.execute(friend.id())).hasSize(1);

        WatchlistDiff diff = previewUpdate.execute(owner.id(), created.id(), new ByteArrayInputStream(CSV_V1.getBytes(StandardCharsets.UTF_8)));
        assertThat(diff.added()).extracting(MediaItem::id).containsExactly(shawshankId);
        assertThat(diff.removed()).extracting(MediaItem::id).containsExactly(godfatherId);

        Watchlist selective = updateWatchlist.execute(
                owner.id(),
                created.id(),
                new ByteArrayInputStream(CSV_V1.getBytes(StandardCharsets.UTF_8)),
                Set.of(),
                Set.of(godfatherId),
                Set.of(shawshankId)
        );
        assertThat(selective.mediaItemIds()).containsExactlyInAnyOrder(godfatherId, shawshankId);
        assertThat(userRepo.findById(owner.id()).orElseThrow().seenMediaIds()).contains(shawshankId);
    }
}
