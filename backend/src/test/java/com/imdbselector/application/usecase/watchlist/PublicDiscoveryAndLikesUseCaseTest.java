package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagEdge;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagNodeCount;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagTreeData;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistHit;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistSearchPage;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryWatchlistLikeRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicDiscoveryAndLikesUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-06-15T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void toggleWatchlistLikeAllowsPublicCommunityAndOfficialListsAndRejectsPrivateAndGuest() {
        UserId ownerId = UserId.random();
        UserId viewerId = UserId.random();
        Watchlist publicList = Watchlist.create(ownerId, "Public Classics", List.of(), T0);
        publicList.changeVisibility(WatchlistVisibility.PUBLIC, "PUB123", T0);
        Watchlist officialList = Watchlist.createOfficial(ownerId, "Official Picks", List.of(), T0);
        Watchlist privateList = Watchlist.create(ownerId, "Secret List", List.of(), T0);
        Watchlist friendsList = Watchlist.create(ownerId, "Friends List", List.of(), T0);
        friendsList.changeVisibility(WatchlistVisibility.FRIENDS, null, T0);

        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository(
                publicList, officialList, privateList, friendsList
        );
        InMemoryWatchlistLikeRepository likeRepo = new InMemoryWatchlistLikeRepository();
        ToggleWatchlistLikeUseCase useCase = new ToggleWatchlistLikeUseCase(
                watchlistRepo, likeRepo, new NoopTransactionPort(), FIXED_CLOCK
        );

        ToggleWatchlistLikeUseCase.ToggleWatchlistLikeResult liked = useCase.execute(viewerId, publicList.id());
        assertThat(liked.liked()).isTrue();
        assertThat(liked.likeCount()).isEqualTo(1);

        ToggleWatchlistLikeUseCase.ToggleWatchlistLikeResult unliked = useCase.execute(viewerId, publicList.id());
        assertThat(unliked.liked()).isFalse();
        assertThat(unliked.likeCount()).isEqualTo(0);

        ToggleWatchlistLikeUseCase.ToggleWatchlistLikeResult officialLiked = useCase.execute(viewerId, officialList.id());
        assertThat(officialLiked.liked()).isTrue();
        assertThat(officialLiked.likeCount()).isEqualTo(1);

        assertThatThrownBy(() -> useCase.execute(null, publicList.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> useCase.execute(viewerId, privateList.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> useCase.execute(viewerId, friendsList.id()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void publicTagTreeBuildsCycleSafeHierarchyOrderedByCuratedAndCount() {
        Tag horror = new Tag(TagId.random(), TagSlug.of("horror"), "Horror", TagOrigin.SYSTEM, null, true, false);
        Tag folkHorror = new Tag(TagId.random(), TagSlug.of("folk-horror"), "Folk Horror", TagOrigin.USER, null, false, false);
        Tag slasher = new Tag(TagId.random(), TagSlug.of("slasher"), "Slasher", TagOrigin.USER, null, false, false);
        Tag indie = new Tag(TagId.random(), TagSlug.of("indie"), "Indie", TagOrigin.USER, null, false, false);

        PublicTagTreeData data = new PublicTagTreeData(
                List.of(
                        new PublicTagNodeCount(indie, 12),
                        new PublicTagNodeCount(horror, 8),
                        new PublicTagNodeCount(folkHorror, 5),
                        new PublicTagNodeCount(slasher, 3)
                ),
                List.of(
                        new PublicTagEdge(TagSlug.of("horror"), TagSlug.of("folk-horror"), 4),
                        new PublicTagEdge(TagSlug.of("folk-horror"), TagSlug.of("horror"), 2),
                        new PublicTagEdge(TagSlug.of("horror"), TagSlug.of("slasher"), 3),
                        new PublicTagEdge(TagSlug.of("slasher"), TagSlug.of("slasher"), 5)
                )
        );

        PublicWatchlistSearchPort port = new PublicWatchlistSearchPort() {
            @Override
            public PublicWatchlistSearchPage search(LibrarySearchQuery query, UserId viewerId) {
                return new PublicWatchlistSearchPage(List.of(), List.of(), false, null);
            }

            @Override
            public PublicTagTreeData loadPublicTagTree() {
                return data;
            }
        };

        GetPublicTagTreeUseCase useCase = new GetPublicTagTreeUseCase(port);
        List<GetPublicTagTreeUseCase.PublicTagTreeNode> roots = useCase.execute();

        assertThat(roots).extracting(node -> node.tag().slug().value())
                .containsExactly("horror", "indie");
        assertThat(roots.get(0).children()).extracting(node -> node.tag().slug().value())
                .containsExactly("folk-horror", "slasher");
    }

    @Test
    void searchPublicWatchlistsHydratesLiveLinkedPublicItemCountsForGuestsWithoutLeakingPrivateSources() {
        UserId ownerId = UserId.random();
        MediaId m1 = MediaId.random();
        MediaId m2 = MediaId.random();
        MediaId m3 = MediaId.random();

        Watchlist publicSource = Watchlist.create(ownerId, "Public Source", List.of(m1, m2), T0);
        publicSource.changeVisibility(WatchlistVisibility.PUBLIC, "PUBSRC1", T0);
        Watchlist privateSource = Watchlist.create(ownerId, "Private Source", List.of(m3), T0);

        LiveWatchlistDefinition definition = new LiveWatchlistDefinition(
                LiveWatchlistOperator.UNION,
                List.of(
                        new LiveWatchlistSource.Persisted(publicSource.id()),
                        new LiveWatchlistSource.Persisted(privateSource.id())
                )
        );
        Watchlist livePublic = Watchlist.createLiveLinked(
                ownerId, "Live Public Blend", definition, WatchlistVisibility.PUBLIC, T0
        );

        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository(
                publicSource, privateSource, livePublic
        );
        LiveWatchlistResolver resolver = new LiveWatchlistResolver(
                watchlistRepo, null, null, null, null, null
        );
        PublicWatchlistSearchPort port = (query, viewerId) -> new PublicWatchlistSearchPage(
                List.of(),
                List.of(new PublicWatchlistHit(
                        livePublic.id(),
                        livePublic.name(),
                        0,
                        T0,
                        ownerId,
                        "curator",
                        false,
                        2,
                        List.of(),
                        5,
                        false,
                        true,
                        LiveWatchlistOperator.UNION,
                        T0
                )),
                false,
                null
        );

        SearchPublicWatchlistsUseCase useCase = new SearchPublicWatchlistsUseCase(port, watchlistRepo, resolver);
        PublicWatchlistSearchPage guestPage = useCase.execute(null, "", null, "MOST_LIKED", 20, 0, null);
        PublicWatchlistSearchPage ownerPage = useCase.execute(ownerId, "", null, "MOST_LIKED", 20, 0, null);

        assertThat(guestPage.community().get(0).itemCount()).isEqualTo(2);
        assertThat(ownerPage.community().get(0).itemCount()).isEqualTo(3);
    }
}
