package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase.TagLinkInput;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminTagsUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private InMemoryUserRepository userRepo;
    private InMemoryWatchlistRepository watchlistRepo;
    private InMemoryWatchlistTagRepository tagRepo;
    private TransactionPort tx;

    private User admin;
    private User regularUser;
    private Watchlist officialWatchlist;
    private Watchlist userWatchlist;

    @BeforeEach
    void setUp() {
        userRepo = new InMemoryUserRepository();
        watchlistRepo = new InMemoryWatchlistRepository();
        tagRepo = new InMemoryWatchlistTagRepository(
                new Tag(new TagId(UUID.randomUUID()), TagSlug.of("sci-fi"), "Sci-Fi", TagOrigin.SYSTEM, null, true),
                new Tag(new TagId(UUID.randomUUID()), TagSlug.of("fantasy"), "Fantasy", TagOrigin.SYSTEM, null, true),
                new Tag(new TagId(UUID.randomUUID()), TagSlug.of("cyberpunk"), "Cyberpunk", TagOrigin.USER, null, false)
        );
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

        admin = User.builder(UserId.random(), "boss")
                .passwordHash("hash:secret123")
                .createdAt(NOW)
                .role(UserRole.ADMIN)
                .build();
        regularUser = User.register("viewer", "hash:viewer123", NOW);
        userRepo.save(admin);
        userRepo.save(regularUser);

        officialWatchlist = Watchlist.createOfficial(admin.id(), "Official Sci-Fi", List.of(), NOW);
        userWatchlist = Watchlist.create(regularUser.id(), "Viewer List", List.of(), NOW);
        watchlistRepo.save(officialWatchlist);
        watchlistRepo.save(userWatchlist);
    }

    @Test
    void adminSetsOfficialWatchlistTagsAndLinksAndListsThem() {
        SetOfficialWatchlistTagsAdminUseCase setTags =
                new SetOfficialWatchlistTagsAdminUseCase(userRepo, watchlistRepo, tagRepo, tx);
        ListOfficialWatchlistsAdminUseCase listOfficials =
                new ListOfficialWatchlistsAdminUseCase(userRepo, watchlistRepo, tagRepo);

        WatchlistSummary updated = setTags.execute(
                admin.id(),
                officialWatchlist.id(),
                List.of("sci-fi", "fantasy", "cyberpunk"),
                List.of(
                        new TagLinkInput("sci-fi", "cyberpunk"),
                        new TagLinkInput("fantasy", "cyberpunk")
                )
        );

        assertThat(updated.tags()).extracting(tag -> tag.slug().value())
                .containsExactlyInAnyOrder("sci-fi", "fantasy", "cyberpunk");
        assertThat(updated.tagLinks()).containsExactlyInAnyOrder(
                new TagLink(TagSlug.of("sci-fi"), TagSlug.of("cyberpunk")),
                new TagLink(TagSlug.of("fantasy"), TagSlug.of("cyberpunk"))
        );

        List<WatchlistSummary> listed = listOfficials.execute(admin.id());
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).tags()).hasSize(3);
        assertThat(listed.get(0).tagLinks()).hasSize(2);
    }

    @Test
    void nonAdminAndNonOfficialWatchlistAreRejected() {
        SetOfficialWatchlistTagsAdminUseCase setTags =
                new SetOfficialWatchlistTagsAdminUseCase(userRepo, watchlistRepo, tagRepo, tx);

        assertThatThrownBy(() -> setTags.execute(
                regularUser.id(), officialWatchlist.id(), List.of("sci-fi"), List.of()))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> setTags.execute(
                admin.id(), userWatchlist.id(), List.of("sci-fi"), List.of()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cyclicTagLinksAreRejected() {
        SetOfficialWatchlistTagsAdminUseCase setTags =
                new SetOfficialWatchlistTagsAdminUseCase(userRepo, watchlistRepo, tagRepo, tx);

        assertThatThrownBy(() -> setTags.execute(
                admin.id(),
                officialWatchlist.id(),
                List.of("sci-fi", "fantasy"),
                List.of(
                        new TagLinkInput("sci-fi", "fantasy"),
                        new TagLinkInput("fantasy", "sci-fi")
                )
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void adminListsCreatesPromotesAndUncuratesTags() {
        ListCuratedTagsAdminUseCase listCurated = new ListCuratedTagsAdminUseCase(userRepo, tagRepo);
        AddCuratedTagAdminUseCase addCurated = new AddCuratedTagAdminUseCase(userRepo, tagRepo, tx);
        SetTagCuratedAdminUseCase setCurated = new SetTagCuratedAdminUseCase(userRepo, tagRepo, tx);

        assertThat(listCurated.execute(admin.id())).extracting(tag -> tag.slug().value())
                .containsExactly("fantasy", "sci-fi");

        Tag created = addCurated.execute(admin.id(), "Space Opera");
        assertThat(created.slug().value()).isEqualTo("space-opera");
        assertThat(created.curated()).isTrue();

        Tag promoted = addCurated.execute(admin.id(), "Cyberpunk");
        assertThat(promoted.slug().value()).isEqualTo("cyberpunk");
        assertThat(promoted.curated()).isTrue();

        Tag uncurated = setCurated.execute(admin.id(), "cyberpunk", false);
        assertThat(uncurated.curated()).isFalse();

        assertThat(listCurated.execute(admin.id())).extracting(tag -> tag.slug().value())
                .containsExactly("fantasy", "sci-fi", "space-opera");

        Tag normalCreated = addCurated.execute(admin.id(), "Time Travel", false);
        assertThat(normalCreated.slug().value()).isEqualTo("time-travel");
        assertThat(normalCreated.curated()).isFalse();
        assertThat(tagRepo.searchAvailableTags("time", 10)).extracting(tag -> tag.slug().value())
                .containsExactly("time-travel");

        assertThatThrownBy(() -> addCurated.execute(regularUser.id(), "Indie"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> addCurated.execute(admin.id(), "   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> setCurated.execute(admin.id(), "does-not-exist", true))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
