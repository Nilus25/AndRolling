package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.auth.AuthSession;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.UserExportData;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountAndExportTest {

    @Test
    void changesPasswordWhenCurrentMatchesAndRevokesOldTokens() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", Clock.systemUTC(), Duration.ofHours(1));
        ChangePasswordUseCase useCase = new ChangePasswordUseCase(
                userRepo, hasher, tokenPort, new NoopTransactionPort());

        User user = User.register("Nil", hasher.hash("oldpass123"));
        userRepo.save(user);

        assertThatThrownBy(() -> useCase.execute(user.id(), "wrongpass", "newpass123"))
                .isInstanceOf(UnauthorizedException.class);

        assertThatThrownBy(() -> useCase.execute(user.id(), "oldpass123", "oldpass123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("different");

        assertThatThrownBy(() -> useCase.execute(user.id(), "oldpass123", "short"))
                .isInstanceOf(IllegalArgumentException.class);

        AuthSession session = useCase.execute(user.id(), "oldpass123", "newpass123");
        assertThat(session.token()).isNotBlank();
        User saved = userRepo.findById(user.id()).orElseThrow();
        assertThat(hasher.matches("newpass123", saved.passwordHash())).isTrue();
        assertThat(saved.tokenVersion()).isEqualTo(1);
    }

    @Test
    void exportsSeenMoviesOwnedWatchlistsAndHidesPrivateDormantSubscriptions() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

        User nil = User.register("Nil", "hash");
        User friend = User.register("Alex", "hash");
        userRepo.save(nil);
        userRepo.save(friend);

        MediaItem m1 = new MediaItem(MediaId.random(), new ImdbId("tt0111161"), "Shawshank", "Darabont",
                null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        MediaItem m2 = new MediaItem(MediaId.random(), new ImdbId("tt0468569"), "The Dark Knight", "Nolan",
                null, null, MediaType.MOVIE, null, Set.of(Genre.ACTION), MetadataSource.CSV);
        MediaItem m3 = new MediaItem(MediaId.random(), new ImdbId("tt1375666"), "Inception", "Nolan",
                null, null, MediaType.MOVIE, null, Set.of(Genre.SCI_FI), MetadataSource.CSV);
        mediaRepo.upsertAuthoritative(List.of(m1, m2, m3));

        nil.markAsSeen(m1.id());
        userRepo.save(nil);

        Watchlist owned = Watchlist.create(nil.id(), "My Favorites", List.of(m1.id(), m2.id()));
        Watchlist friendShared = Watchlist.create(friend.id(), "Alex Picks", List.of(m3.id()));
        friendShared.changeVisibility(WatchlistVisibility.SHARED, "SHARE123", fixedClock.instant());
        Watchlist friendPrivate = Watchlist.create(friend.id(), "Alex Private", List.of(m3.id()));
        watchlistRepo.save(owned);
        watchlistRepo.save(friendShared);
        watchlistRepo.save(friendPrivate);
        subRepo.subscribe(nil.id(), friendShared.id());
        subRepo.subscribe(nil.id(), friendPrivate.id());

        ExportUserDataUseCase useCase = new ExportUserDataUseCase(userRepo, watchlistRepo, subRepo, mediaRepo, fixedClock);
        UserExportData result = useCase.execute(nil.id());

        assertThat(result.exportedAt()).isEqualTo(fixedClock.instant());
        assertThat(result.seenMovies()).containsExactly(m1);
        assertThat(result.ownedWatchlists()).hasSize(1);
        assertThat(result.ownedWatchlists().get(0).items()).containsExactly(m1, m2);
        assertThat(result.subscriptions()).hasSize(1);
        assertThat(result.subscriptions().get(0).watchlist().name()).isEqualTo("Alex Picks");
        assertThat(result.subscriptions().get(0).ownerName()).isEqualTo("Alex");
    }
}
