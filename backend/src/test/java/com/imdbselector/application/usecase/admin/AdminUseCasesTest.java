package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryUserRepository userRepo;
    private InMemoryWatchlistRepository watchlistRepo;
    private InMemoryMediaItemRepository mediaRepo;
    private InMemoryWatchlistSubscriptionRepository subRepo;
    private TransactionPort tx;
    private PasswordHasherPort hasher;

    private User admin;
    private User regularUser;

    @BeforeEach
    void setUp() {
        userRepo = new InMemoryUserRepository();
        watchlistRepo = new InMemoryWatchlistRepository();
        mediaRepo = new InMemoryMediaItemRepository();
        subRepo = new InMemoryWatchlistSubscriptionRepository();
        tx = new TransactionPort() {
            @Override
            public <T> T inTransaction(Supplier<T> work) {
                return work.get();
            }

            @Override
            public void inTransaction(Runnable work) {
                work.run();
            }
        };
        hasher = new PasswordHasherPort() {
            @Override
            public String hash(String plainPassword) {
                return "hash:" + plainPassword;
            }

            @Override
            public boolean matches(String plainPassword, String hashedPassword) {
                return ("hash:" + plainPassword).equals(hashedPassword);
            }
        };

        admin = User.builder(UserId.random(), "boss")
                .passwordHash("hash:secret123")
                .createdAt(NOW)
                .role(UserRole.ADMIN)
                .build();
        regularUser = User.register("viewer", "hash:viewer123", NOW);
        userRepo.save(admin);
        userRepo.save(regularUser);
    }

    @Test
    void nonAdminIsRejectedByAdminUseCases() {
        GetAdminOverviewUseCase overview = new GetAdminOverviewUseCase(userRepo, watchlistRepo, mediaRepo);
        ListUsersAdminUseCase listUsers = new ListUsersAdminUseCase(userRepo);

        assertThatThrownBy(() -> overview.execute(regularUser.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> listUsers.execute(regularUser.id()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cannotDemoteOrDeleteLastAdminOrSelf() {
        UpdateUserRoleAdminUseCase updateRole = new UpdateUserRoleAdminUseCase(userRepo, tx);
        DeleteUserAdminUseCase deleteAdmin = new DeleteUserAdminUseCase(
                userRepo, new DeleteUserUseCase(userRepo, watchlistRepo, subRepo, tx), tx);

        assertThatThrownBy(() -> updateRole.execute(admin.id(), admin.id(), UserRole.USER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("last remaining admin");

        assertThatThrownBy(() -> deleteAdmin.execute(admin.id(), admin.id()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("own account");
    }

    @Test
    void adminCanPromoteResetPasswordAndCreateRenameDeleteOfficialWatchlist() {
        UpdateUserRoleAdminUseCase updateRole = new UpdateUserRoleAdminUseCase(userRepo, tx);
        ResetUserPasswordAdminUseCase resetPw = new ResetUserPasswordAdminUseCase(userRepo, hasher, tx);

        updateRole.execute(admin.id(), regularUser.id(), UserRole.ADMIN);
        assertThat(userRepo.findById(regularUser.id()).orElseThrow().isAdmin()).isTrue();

        resetPw.execute(admin.id(), regularUser.id(), "newsecret123");
        User updated = userRepo.findById(regularUser.id()).orElseThrow();
        assertThat(updated.passwordHash()).isEqualTo("hash:newsecret123");
        assertThat(updated.tokenVersion()).isEqualTo(1);

        MediaItem item = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(new Rating(new BigDecimal("9.3")))
                .runtimeMinutes(142)
                .imdbVotes(2900000)
                .imdbUrl("https://www.imdb.com/title/tt0111161/")
                .genres(Set.of(Genre.fromLabel("Drama")))
                .source(MetadataSource.CSV)
                .build();
        CreateOfficialWatchlistUseCase createOfficial = new CreateOfficialWatchlistUseCase(
                userRepo,
                watchlistRepo,
                mediaRepo,
                stream -> new com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult(
                        List.of(new com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry(
                                item.imdbId(), item.tmdbId(), item.mediaType(), item.title(),
                                item.releaseYear() == null ? null : item.releaseYear().value(),
                                null, null, null, null, item)),
                        List.of()),
                tx,
                CLOCK);
        RenameOfficialWatchlistUseCase renameOfficial = new RenameOfficialWatchlistUseCase(userRepo, watchlistRepo, tx, CLOCK);
        DeleteOfficialWatchlistUseCase deleteOfficial = new DeleteOfficialWatchlistUseCase(
                userRepo, watchlistRepo, subRepo, tx);

        Watchlist created = createOfficial.execute(admin.id(), "Top Classics", new ByteArrayInputStream(new byte[0]));
        assertThat(created.official()).isTrue();

        Watchlist renamed = renameOfficial.execute(admin.id(), created.id(), "All-Time Classics");
        assertThat(renamed.name()).isEqualTo("All-Time Classics");

        AdminOverview overview = new GetAdminOverviewUseCase(userRepo, watchlistRepo, mediaRepo).execute(admin.id());
        assertThat(overview.officialWatchlists()).isEqualTo(1);
        assertThat(overview.totalMediaItems()).isEqualTo(1);
        assertThat(overview.totalAdmins()).isEqualTo(2);

        deleteOfficial.execute(admin.id(), created.id());
        assertThat(watchlistRepo.findById(created.id())).isEmpty();
        assertThat(userRepo.findByName(SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME)).isPresent();
    }
}
