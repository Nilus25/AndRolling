package com.imdbselector.application.usecase;

import com.imdbselector.application.port.out.OfficialCatalogSourcePort;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.out.csv.ClasspathOfficialCatalogSource;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SeedOfficialWatchlistsUseCaseTest {

    private static final String CSV_V1 = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,1994,Drama,Frank Darabont
            """;

    private static final String CSV_V2 = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,1994,Drama,Frank Darabont
            tt0068646,The Godfather,https://www.imdb.com/title/tt0068646/,Movie,9.2,1972,"Crime, Drama",Francis Ford Coppola
            """;

    @Test
    void seedsClasspathStarterCatalogUnderNonLoginableAndRollingCuratorIdempotently() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        ClasspathOfficialCatalogSource catalogSource = new ClasspathOfficialCatalogSource();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);

        SeedOfficialWatchlistsUseCase seeder = new SeedOfficialWatchlistsUseCase(
                userRepo, wlRepo, mediaRepo, csvParser, catalogSource, noopTx, clock);

        seeder.execute();

        User curator = userRepo.findByName(SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME).orElseThrow();
        assertThat(curator.passwordHash()).isNull();

        List<Watchlist> seeded = wlRepo.findByOwner(curator.id());
        assertThat(seeded).hasSizeGreaterThanOrEqualTo(20);
        assertThat(seeded).allSatisfy(w -> {
            assertThat(w.official()).isTrue();
            assertThat(w.visibility()).isEqualTo(WatchlistVisibility.PUBLIC);
            assertThat(w.shareCode()).isNull();
            assertThat(w.mediaItemIds()).isNotEmpty();
        });
        assertThat(seeded).extracting(Watchlist::name)
                .contains("All-Timer Movies", "Best War Movies", "Best Westerns", "Best Musicals", "Best Thrillers", "Best Romances", "Best Sci-Fi Movies", "Best Fantasy Movies", "Best Comedies", "Best Animated", "Best Adventures", "Best Horror Movies", "Under 90 Minutes", "Hidden Gems", "For Real Yearners", "Pre-1960s Classics", "Best TV Series", "A Taste of Catalunya", "Arthouse Essentials", "So Bad They're Good");
        assertThat(wlRepo.findOfficialPublicSummaries()).hasSize(seeded.size());

        List<WatchlistId> initialIds = seeded.stream().map(Watchlist::id).toList();
        seeder.execute();

        List<Watchlist> afterRepeat = wlRepo.findByOwner(curator.id());
        assertThat(afterRepeat).extracting(Watchlist::id).containsExactlyInAnyOrderElementsOf(initialIds);

        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        LoginUserUseCase loginUseCase = new LoginUserUseCase(userRepo, hasher, tokenPort);
        RegisterUserUseCase registerUseCase = new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock);

        assertThatThrownBy(() -> loginUseCase.execute("AndRolling", "anypassword123"))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> registerUseCase.execute("AndRolling", "anypassword123"))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void updatesExistingOfficialWatchlistItemsWhenSourceChanges() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);

        AtomicReference<String> currentCsv = new AtomicReference<>(CSV_V1);
        OfficialCatalogSourcePort dynamicSource = () -> List.of(
                new OfficialCatalogSourcePort.OfficialWatchlistSource(
                        "Curated Picks",
                        currentCsv.get().getBytes(StandardCharsets.UTF_8)
                )
        );

        SeedOfficialWatchlistsUseCase seeder = new SeedOfficialWatchlistsUseCase(
                userRepo, wlRepo, mediaRepo, csvParser, dynamicSource, noopTx, clock);

        seeder.execute();
        User curator = userRepo.findByName(SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME).orElseThrow();
        Watchlist first = wlRepo.findByOwnerAndName(curator.id(), "Curated Picks").orElseThrow();
        MediaId shawshankId = mediaRepo.findByImdbId(new ImdbId("tt0111161")).orElseThrow().id();
        assertThat(first.mediaItemIds()).containsExactly(shawshankId);

        currentCsv.set(CSV_V2);
        seeder.execute();

        Watchlist updated = wlRepo.findByOwnerAndName(curator.id(), "Curated Picks").orElseThrow();
        MediaId godfatherId = mediaRepo.findByImdbId(new ImdbId("tt0068646")).orElseThrow().id();
        assertThat(updated.id()).isEqualTo(first.id());
        assertThat(updated.official()).isTrue();
        assertThat(updated.mediaItemIds()).containsExactly(shawshankId, godfatherId);
    }
}
