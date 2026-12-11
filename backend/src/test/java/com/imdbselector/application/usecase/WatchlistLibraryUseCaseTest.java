package com.imdbselector.application.usecase;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.RenameWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RestoreWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistLibraryUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-01-01T12:00:00Z");

    private static MediaItem movie(String imdb, String title) {
        return MediaItem.builder(MediaId.random(), title, MediaType.MOVIE)
                .imdbId(new ImdbId(imdb))
                .director("Director")
                .releaseYear(new ReleaseYear(2020))
                .imdbRating(new Rating(BigDecimal.valueOf(8.0)))
                .imdbUrl("https://www.imdb.com/title/" + imdb + "/")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
    }

    @Test
    void renameEnforcesOwnershipOfficialAndCaseInsensitiveUniqueness() {
        UserId owner = UserId.random();
        UserId other = UserId.random();
        InMemoryUserRepository userRepo = new InMemoryUserRepository(
                User.builder(owner, "owner").passwordHash("hash").createdAt(T0).build(),
                User.builder(other, "other").passwordHash("hash").createdAt(T0).build()
        );
        Watchlist listA = Watchlist.create(owner, "Favorites", List.of(), T0);
        Watchlist listB = Watchlist.create(owner, "Sci-Fi", List.of(), T0);
        Watchlist official = Watchlist.createOfficial(owner, "Official Top", List.of(), T0);
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository(listA, listB, official);
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();

        RenameWatchlistUseCase rename = new RenameWatchlistUseCase(
                repo, pinRepo, tagRepo, userRepo, new NoopTransactionPort(), Clock.fixed(T0, ZoneOffset.UTC));

        WatchlistSummary renamed = rename.execute(owner, listA.id(), "My Favorites");
        assertThat(renamed.name()).isEqualTo("My Favorites");

        assertThatThrownBy(() -> rename.execute(other, listA.id(), "Hacked"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> rename.execute(owner, listA.id(), "sci-fi"))
                .isInstanceOf(DuplicateResourceException.class);
        assertThatThrownBy(() -> rename.execute(owner, official.id(), "Renamed Official"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void pinEnforcesMaxFiveAndAccess() {
        UserId owner = UserId.random();
        UserId stranger = UserId.random();
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository();
        List<Watchlist> lists = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Watchlist w = Watchlist.create(owner, "List " + i, List.of(), T0);
            repo.save(w);
            lists.add(w);
        }
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        PinWatchlistUseCase pinUseCase = new PinWatchlistUseCase(
                repo, subRepo, pinRepo, new NoopTransactionPort(), Clock.fixed(T0, ZoneOffset.UTC));

        assertThatThrownBy(() -> pinUseCase.pin(stranger, lists.get(0).id()))
                .isInstanceOf(ForbiddenException.class);

        for (int i = 0; i < 5; i++) {
            pinUseCase.pin(owner, lists.get(i).id());
        }
        assertThat(pinRepo.countPinnedByUser(owner)).isEqualTo(5);

        assertThatThrownBy(() -> pinUseCase.pin(owner, lists.get(5).id()))
                .isInstanceOf(DuplicateResourceException.class);

        pinUseCase.unpin(owner, lists.get(0).id());
        pinUseCase.pin(owner, lists.get(5).id());
        assertThat(pinRepo.isPinned(owner, lists.get(5).id())).isTrue();
    }

    @Test
    void tagsEnforceMaxTenAndExistingDatabaseTags() {
        UserId owner = UserId.random();
        Watchlist list = Watchlist.create(owner, "Tagged", List.of(), T0);
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository(list);
        List<Tag> seeded = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            seeded.add(new Tag(TagId.random(), TagSlug.of("tag-" + i), "Tag " + i, TagOrigin.SYSTEM, (long) (i + 1)));
        }
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository(seeded.toArray(Tag[]::new));
        SetWatchlistTagsUseCase setTags = new SetWatchlistTagsUseCase(repo, tagRepo, new NoopTransactionPort());

        List<String> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add("tag-" + i);
        }
        assertThatThrownBy(() -> setTags.execute(owner, list.id(), eleven))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> setTags.execute(owner, list.id(), List.of("non-existent")))
                .isInstanceOf(ResourceNotFoundException.class);

        List<Tag> saved = setTags.execute(owner, list.id(), eleven.subList(0, 10));
        assertThat(saved).hasSize(10);
        assertThat(setTags.searchAvailableTags("tag-1", 5)).hasSize(2);
    }

    @Test
    void softDeleteRestoreAndPurgeLifecycle() {
        UserId owner = UserId.random();
        UserId subscriber = UserId.random();
        InMemoryUserRepository userRepo = new InMemoryUserRepository(
                User.builder(owner, "owner").passwordHash("hash").createdAt(T0).build(),
                User.builder(subscriber, "sub").passwordHash("hash").createdAt(T0).build()
        );
        Watchlist shared = new Watchlist(
                WatchlistId.random(), owner, "Weekend", WatchlistVisibility.PUBLIC, null, List.of(), T0, T0, false, null);
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository(shared);
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        subRepo.subscribe(subscriber, shared.id());
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        pinRepo.pin(new WatchlistPin(owner, shared.id(), T0));
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository(
                Tag.userCreated(TagSlug.of("cozy"), "Cozy"));
        tagRepo.replaceTags(shared.id(), List.of(TagSlug.of("cozy")));

        DeleteWatchlistUseCase softDelete = new DeleteWatchlistUseCase(
                repo, subRepo, new NoopTransactionPort(), Clock.fixed(T0, ZoneOffset.UTC));
        softDelete.execute(owner, shared.id());

        assertThat(repo.findById(shared.id())).isEmpty();
        ListAccessibleWatchlistsUseCase listAccessible = new ListAccessibleWatchlistsUseCase(
                repo, subRepo, userRepo, pinRepo, tagRepo);
        assertThat(listAccessible.execute(subscriber)).isEmpty();
        assertThat(subRepo.isSubscribed(subscriber, shared.id())).isTrue();

        RestoreWatchlistUseCase restore = new RestoreWatchlistUseCase(
                repo, pinRepo, tagRepo, userRepo, new NoopTransactionPort(), Clock.fixed(T0.plusSeconds(60), ZoneOffset.UTC));

        assertThatThrownBy(() -> restore.execute(subscriber, shared.id()))
                .isInstanceOf(ResourceNotFoundException.class);

        Watchlist duplicate = Watchlist.create(owner, "Weekend", List.of(), T0.plusSeconds(10));
        repo.save(duplicate);
        assertThatThrownBy(() -> restore.execute(owner, shared.id()))
                .isInstanceOf(DuplicateResourceException.class);

        repo.deleteById(duplicate.id());
        WatchlistSummary restored = restore.execute(owner, shared.id());
        assertThat(restored.name()).isEqualTo("Weekend");
        assertThat(listAccessible.execute(subscriber)).hasSize(1);

        softDelete.execute(owner, shared.id());
        PurgeDeletedWatchlistsUseCase purgeBeforeExpiry = new PurgeDeletedWatchlistsUseCase(
                repo, subRepo, pinRepo, tagRepo, new NoopTransactionPort(),
                Clock.fixed(T0.plus(Duration.ofDays(10)), ZoneOffset.UTC),
                Duration.ofDays(30));
        assertThat(purgeBeforeExpiry.execute()).isEqualTo(0);

        PurgeDeletedWatchlistsUseCase purgeAfterExpiry = new PurgeDeletedWatchlistsUseCase(
                repo, subRepo, pinRepo, tagRepo, new NoopTransactionPort(),
                Clock.fixed(T0.plus(Duration.ofDays(31)), ZoneOffset.UTC),
                Duration.ofDays(30));
        assertThat(purgeAfterExpiry.execute()).isEqualTo(1);
        assertThat(repo.findByIdIncludingDeleted(shared.id())).isEmpty();
        assertThat(pinRepo.isPinned(owner, shared.id())).isFalse();
        assertThat(tagRepo.findTagsByWatchlistId(shared.id())).isEmpty();
        assertThat(subRepo.isSubscribed(subscriber, shared.id())).isFalse();
    }

    @Test
    void cloneAndVirtualListsWorkEndToEnd() {
        UserId userId = UserId.random();
        MediaItem seenMovie = movie("tt0000001", "Seen Film");
        MediaItem progShow = movie("tt0000002", "In Progress Show");
        InMemoryUserRepository userRepo = new InMemoryUserRepository(
                User.builder(userId, "cinephile")
                        .passwordHash("hash")
                        .seenMediaIds(Set.of(seenMovie.id()))
                        .inProgressMediaIds(Set.of(progShow.id()))
                        .createdAt(T0)
                        .build());
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository(List.of(seenMovie, progShow));
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        virtualPort.put(userId, VirtualWatchlistKind.SEEN, List.of(seenMovie.id()));
        virtualPort.put(userId, VirtualWatchlistKind.IN_PROGRESS, List.of(progShow.id()));

        GetWatchlistItemsUseCase getItems = TestFixtures.getWatchlistItems(
                repo, subRepo, mediaRepo, userRepo, null, virtualPort, ScoreSourcePreference.OMDB);
        assertThat(getItems.execute(
                userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN),
                FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC))
                .extracting(v -> v.item().id())
                .containsExactly(seenMovie.id());

        assertThatThrownBy(() -> getItems.execute(
                null, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN),
                FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC))
                .isInstanceOf(UnauthorizedException.class);

        ExportWatchlistCsvUseCase exportCsv = new ExportWatchlistCsvUseCase(
                getItems, new OpenCsvWatchlistWriter(Clock.fixed(T0, ZoneOffset.UTC)));
        assertThat(exportCsv.execute(
                userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN),
                FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC).csvBytes())
                .isNotEmpty();

        SelectRandomMediaUseCase select = new SelectRandomMediaUseCase(
                repo, subRepo, mediaRepo, userRepo, null, virtualPort, null, RegionCode.of("ES"),
                new NoopTransactionPort(), new CinemaRoulette(new Random(42)),
                Clock.fixed(T0, ZoneOffset.UTC), ScoreSourcePreference.OMDB);
        assertThat(select.executeWithReel(
                new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN), userId, FilterCriteria.unfiltered()).picked().id())
                .isEqualTo(seenMovie.id());

        CloneWatchlistUseCase clone = new CloneWatchlistUseCase(
                repo, subRepo, virtualPort, userRepo, new NoopTransactionPort(), Clock.fixed(T0, ZoneOffset.UTC));
        WatchlistSummary firstClone = clone.execute(userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN));
        WatchlistSummary secondClone = clone.execute(userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN));
        assertThat(firstClone.name()).isEqualTo("Copy of Watched");
        assertThat(secondClone.name()).isEqualTo("Copy of Watched (2)");
        assertThat(firstClone.visibility()).isEqualTo(WatchlistVisibility.PRIVATE);
        assertThat(firstClone.itemCount()).isEqualTo(1);

        GetWatchlistLibraryUseCase libraryUseCase = new GetWatchlistLibraryUseCase(
                repo, subRepo, new InMemoryWatchlistPinRepository(), new InMemoryWatchlistTagRepository(), virtualPort, userRepo);
        GetWatchlistLibraryUseCase.WatchlistLibrary library = libraryUseCase.execute(userId);
        assertThat(library.mine()).hasSize(2);
        assertThat(library.virtualLists()).hasSize(3);
    }

    @Test
    void tagHierarchySupportsMultiParentRejectsCyclesAndPreSearchFiltersCurated() {
        UserId owner = UserId.random();
        Watchlist list = Watchlist.create(owner, "Speculative", List.of(), T0);
        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository(list);
        Tag fantasy = Tag.curatedSystem(TagSlug.of("fantasy"), "Fantasy");
        Tag sciFi = Tag.curatedSystem(TagSlug.of("sci-fi"), "Sci-Fi");
        Tag cyberpunk = Tag.systemSeed(101L, TagSlug.of("cyberpunk"), "Cyberpunk");
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository(fantasy, sciFi, cyberpunk);
        SetWatchlistTagsUseCase setTags = new SetWatchlistTagsUseCase(repo, tagRepo, new NoopTransactionPort());

        assertThat(setTags.searchAvailableTags("", 10))
                .extracting(t -> t.slug().value())
                .containsExactlyInAnyOrder("fantasy", "sci-fi");
        assertThat(setTags.searchAvailableTags("cyber", 10))
                .extracting(t -> t.slug().value())
                .containsExactly("cyberpunk");

        SetWatchlistTagsUseCase.Result saved = setTags.executeWithLinks(
                owner,
                list.id(),
                List.of("fantasy", "sci-fi", "cyberpunk"),
                List.of(
                        new SetWatchlistTagsUseCase.TagLinkInput("fantasy", "cyberpunk"),
                        new SetWatchlistTagsUseCase.TagLinkInput("sci-fi", "cyberpunk")
                )
        );
        assertThat(saved.tags()).hasSize(3);
        assertThat(saved.tagLinks()).hasSize(2);

        assertThatThrownBy(() -> setTags.executeWithLinks(
                owner,
                list.id(),
                List.of("fantasy", "cyberpunk"),
                List.of(
                        new SetWatchlistTagsUseCase.TagLinkInput("fantasy", "cyberpunk"),
                        new SetWatchlistTagsUseCase.TagLinkInput("cyberpunk", "fantasy")
                )
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void executePagedEnrichesInOwnedWatchlistIdsForAuthenticatedActorOnly() {
        UserId curatorId = UserId.random();
        UserId viewerId = UserId.random();
        MediaItem filmA = movie("tt0000101", "Official A");
        MediaItem filmB = movie("tt0000102", "Official B");
        Watchlist official = Watchlist.createOfficial(curatorId, "Top Official", List.of(filmA.id(), filmB.id()), T0);
        Watchlist viewerOwned = Watchlist.create(viewerId, "My Saved", List.of(filmA.id()), T0);

        InMemoryWatchlistRepository repo = new InMemoryWatchlistRepository(official, viewerOwned);
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository(List.of(filmA, filmB));
        InMemoryUserRepository userRepo = new InMemoryUserRepository(
                User.builder(viewerId, "viewer").passwordHash("hash").createdAt(T0).build());

        CatalogSearchReadPort searchPort = new CatalogSearchReadPort() {
            @Override
            public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
                return new LocalBrowsePage(List.of(), false);
            }

            @Override
            public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
                return List.of();
            }

            @Override
            public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(
                    UserId ownerId,
                    Collection<MediaId> mediaIds
            ) {
                if (!viewerId.equals(ownerId)) {
                    return Map.of();
                }
                Map<MediaId, List<WatchlistId>> map = new HashMap<>();
                for (MediaId mediaId : mediaIds) {
                    if (filmA.id().equals(mediaId)) {
                        map.put(mediaId, List.of(viewerOwned.id()));
                    }
                }
                return map;
            }
        };

        GetWatchlistItemsUseCase getItems = new GetWatchlistItemsUseCase(
                repo,
                subRepo,
                mediaRepo,
                userRepo,
                null,
                null,
                null,
                null,
                searchPort,
                RegionCode.of("ES"),
                ScoreSourcePreference.OMDB
        );

        PagedWatchlistItems signedInPage = getItems.executePaged(
                viewerId, official.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC, 0, 10);
        assertThat(signedInPage.items()).hasSize(2);
        assertThat(signedInPage.items().get(0).inOwnedWatchlistIds()).containsExactly(viewerOwned.id());
        assertThat(signedInPage.items().get(1).inOwnedWatchlistIds()).isEmpty();

        WatchlistDtos.PagedWatchlistItemsResponse dto = WatchlistDtos.PagedWatchlistItemsResponse.from(signedInPage);
        assertThat(dto.items().get(0).inOwnedWatchlistIds())
                .containsExactly(viewerOwned.id().value().toString());
        assertThat(dto.items().get(1).inOwnedWatchlistIds()).isEmpty();

        PagedWatchlistItems guestPage = getItems.executePaged(
                null, official.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC, 0, 10);
        assertThat(guestPage.items()).allSatisfy(item -> assertThat(item.inOwnedWatchlistIds()).isEmpty());
    }
}
