package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.usecase.social.ShareWatchlistWithFriendUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.InvalidQueryException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryFriendshipRepository;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistDirectShareRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveWatchlistUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-20T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void enforcesSingleLevelDepthInaccessibleSourcesVirtualPrivacyAndViewerOnlySharing() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryFriendshipRepository friendRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository shareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = media("tt0133093", "The Matrix");
        MediaItem dune = media("tt1160419", "Dune");
        mediaRepo.upsertAuthoritative(List.of(matrix, dune));

        User alice = User.register("alice_live", "hash", T0);
        User bob = User.register("bob_live", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);
        Friendship friendship = Friendship.request(alice.id(), bob.id(), T0);
        friendship.accept(bob.id(), T0);
        friendRepo.save(friendship);

        Watchlist aliceA = Watchlist.create(alice.id(), "Alice A", List.of(matrix.id()), T0);
        Watchlist aliceB = Watchlist.create(alice.id(), "Alice B", List.of(dune.id()), T0);
        Watchlist bobPrivate = Watchlist.create(bob.id(), "Bob Private", List.of(dune.id()), T0);
        wlRepo.save(aliceA);
        wlRepo.save(aliceB);
        wlRepo.save(bobPrivate);

        LiveWatchlistResolver resolver = new LiveWatchlistResolver(
                wlRepo, friendRepo, shareRepo, virtualPort, userRepo, null);
        CreateLiveWatchlistUseCase createUseCase = new CreateLiveWatchlistUseCase(
                wlRepo, friendRepo, shareRepo, userRepo, resolver, tx, CLOCK);
        UpdateLiveWatchlistUseCase updateUseCase = new UpdateLiveWatchlistUseCase(
                wlRepo, friendRepo, shareRepo, pinRepo, tagRepo, userRepo, resolver, tx, CLOCK);
        ShareWatchlistWithFriendUseCase shareUseCase = new ShareWatchlistWithFriendUseCase(
                wlRepo, friendRepo, shareRepo, tx, CLOCK);

        assertThatThrownBy(() -> createUseCase.execute(
                alice.id(), "Forbidden Live", LiveWatchlistOperator.UNION,
                List.of(aliceA.id().value().toString(), bobPrivate.id().value().toString()),
                WatchlistVisibility.PRIVATE))
                .isInstanceOf(ForbiddenException.class);

        WatchlistSummary created = createUseCase.execute(
                alice.id(), "Alice Union", LiveWatchlistOperator.UNION,
                List.of(aliceA.id().value().toString(), aliceB.id().value().toString()),
                WatchlistVisibility.PRIVATE);
        assertThat(created.liveLinked()).isTrue();
        assertThat(created.itemCount()).isEqualTo(2);

        assertThatThrownBy(() -> createUseCase.execute(
                alice.id(), "Nested Live", LiveWatchlistOperator.UNION,
                List.of(created.id().value().toString(), aliceA.id().value().toString()),
                WatchlistVisibility.PRIVATE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("live-linked");

        assertThatThrownBy(() -> shareUseCase.execute(
                alice.id(), created.id(), bob.id(), WatchlistShareRole.EDITOR))
                .isInstanceOf(ForbiddenException.class);
        shareUseCase.execute(alice.id(), created.id(), bob.id(), WatchlistShareRole.VIEWER);
        assertThat(shareRepo.findRole(created.id(), bob.id())).contains(WatchlistShareRole.VIEWER);

        assertThatThrownBy(() -> createUseCase.execute(
                alice.id(), "Public Virtual Rejected", LiveWatchlistOperator.DIFFERENCE,
                List.of(aliceA.id().value().toString(), "virtual:SEEN"),
                WatchlistVisibility.PUBLIC))
                .isInstanceOf(ForbiddenException.class);

        WatchlistSummary virtualLive = createUseCase.execute(
                alice.id(), "Unseen Alice A", LiveWatchlistOperator.DIFFERENCE,
                List.of(aliceA.id().value().toString(), "virtual:SEEN"),
                null);
        assertThat(virtualLive.visibility()).isEqualTo(WatchlistVisibility.PRIVATE);

        assertThatThrownBy(() -> shareUseCase.execute(
                alice.id(), virtualLive.id(), bob.id(), WatchlistShareRole.VIEWER))
                .isInstanceOf(ForbiddenException.class);

        WatchlistSummary updated = updateUseCase.execute(
                alice.id(), created.id(), LiveWatchlistOperator.INTERSECTION,
                List.of(aliceA.id().value().toString(), aliceB.id().value().toString()));
        assertThat(updated.liveOperator()).isEqualTo(LiveWatchlistOperator.INTERSECTION);
        assertThat(updated.itemCount()).isEqualTo(0);
    }

    @Test
    void resolvesCrossListRefsByPriorityRespectsGuestModeAndCapsCount() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryFriendshipRepository friendRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository shareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();

        User alice = User.register("alice_ref", "hash", T0);
        User bob = User.register("bob_ref", "hash", T0);
        User admin = User.register("admin_ref", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);
        userRepo.save(admin);

        Friendship f = Friendship.request(alice.id(), bob.id(), T0);
        f.accept(bob.id(), T0);
        friendRepo.save(f);

        Watchlist aliceDup = Watchlist.create(alice.id(), "Shared Name", List.of(), T0);
        Watchlist bobSharedDup = Watchlist.create(bob.id(), "Shared Name", List.of(), T0);
        Watchlist bobPrivate = Watchlist.create(bob.id(), "Top Secret", List.of(), T0);
        Watchlist officialPublic = Watchlist.createOfficial(admin.id(), "Official Classics", List.of(), T0);
        wlRepo.save(aliceDup);
        wlRepo.save(bobSharedDup);
        wlRepo.save(bobPrivate);
        wlRepo.save(officialPublic);
        shareRepo.share(new DirectWatchlistShare(
                bobSharedDup.id(), alice.id(), bob.id(), WatchlistShareRole.VIEWER, T0));

        LiveWatchlistResolver liveResolver = new LiveWatchlistResolver(
                wlRepo, friendRepo, shareRepo, virtualPort, userRepo, null);
        AccessibleWatchlistReferenceResolver refResolver = new AccessibleWatchlistReferenceResolver(
                wlRepo, wlRepo, subRepo, friendRepo, shareRepo, liveResolver);

        FilterCriteria authCriteria = FilterCriteria.builder()
                .query("list:\"Shared Name\" AND -list:\"Top Secret\" AND list:watched AND list:\"Official Classics\"")
                .build();
        Map<String, WatchlistTarget> authResolved = refResolver.resolveForSql(authCriteria, alice.id());
        assertThat(authResolved.get(MediaEvaluationContext.normalizeListRefKey("Shared Name")))
                .isEqualTo(new WatchlistTarget.Persisted(aliceDup.id()));
        assertThat(authResolved.get(MediaEvaluationContext.normalizeListRefKey("Top Secret")))
                .isEqualTo(WatchlistTarget.EMPTY);
        assertThat(authResolved.get(MediaEvaluationContext.normalizeListRefKey("watched")))
                .isEqualTo(new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN));
        assertThat(authResolved.get(MediaEvaluationContext.normalizeListRefKey("Official Classics")))
                .isEqualTo(new WatchlistTarget.Persisted(officialPublic.id()));

        Map<String, WatchlistTarget> guestResolved = refResolver.resolveForSql(authCriteria, null);
        assertThat(guestResolved.get(MediaEvaluationContext.normalizeListRefKey("Shared Name")))
                .isEqualTo(WatchlistTarget.EMPTY);
        assertThat(guestResolved.get(MediaEvaluationContext.normalizeListRefKey("watched")))
                .isEqualTo(WatchlistTarget.EMPTY);
        assertThat(guestResolved.get(MediaEvaluationContext.normalizeListRefKey("Official Classics")))
                .isEqualTo(new WatchlistTarget.Persisted(officialPublic.id()));

        List<String> elevenLists = IntStream.rangeClosed(1, 11).mapToObj(i -> "List" + i).toList();
        FilterCriteria tooMany = FilterCriteria.builder()
                .includeLists(Set.copyOf(elevenLists.subList(0, 6)))
                .excludeLists(Set.copyOf(elevenLists.subList(6, 11)))
                .build();
        assertThatThrownBy(() -> refResolver.resolveForSql(tooMany, alice.id()))
                .isInstanceOf(InvalidQueryException.class);
    }

    private static MediaItem media(String imdbId, String title) {
        return MediaItem.builder(MediaId.random(), title, MediaType.MOVIE)
                .imdbId(new ImdbId(imdbId))
                .originalTitle(title)
                .director("Director")
                .releaseYear(new ReleaseYear(2000))
                .genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.CSV)
                .build();
    }
}
