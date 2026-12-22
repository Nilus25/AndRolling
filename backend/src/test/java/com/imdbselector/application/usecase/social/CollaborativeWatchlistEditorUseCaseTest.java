package com.imdbselector.application.usecase.social;

import com.imdbselector.application.usecase.room.CreateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.CreateWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.DeleteWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.GetWatchlistRoomUseCase;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.room.SetWatchlistRoomsEnabledUseCase;
import com.imdbselector.application.usecase.room.WatchlistRoomView;
import com.imdbselector.application.usecase.room.WithdrawWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.PatchWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.RemoveWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.RenameWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SyncMediaWatchlistMembershipUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationCommand;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationResult;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.testdoubles.InMemoryFriendshipRepository;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistDirectShareRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRoomRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CollaborativeWatchlistEditorUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-20T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void domainCanBeEditedByEnforcesOwnerFriendEditorAndRejectsOfficialDeletedAndViewer() {
        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);

        Watchlist regular = Watchlist.create(alice.id(), "Shared Queue", List.of(), T0);
        Watchlist official = Watchlist.createOfficial(alice.id(), "Official", List.of(), T0);
        Watchlist deleted = Watchlist.create(alice.id(), "Deleted", List.of(), T0);
        deleted.softDelete(T0.plusSeconds(10));

        assertThat(regular.canBeEditedBy(alice.id(), false, null)).isTrue();
        assertThat(regular.canBeEditedBy(bob.id(), true, WatchlistShareRole.EDITOR)).isTrue();
        assertThat(regular.canBeEditedBy(bob.id(), false, WatchlistShareRole.EDITOR)).isFalse();
        assertThat(regular.canBeEditedBy(bob.id(), true, WatchlistShareRole.VIEWER)).isFalse();
        assertThat(regular.canBeEditedBy(bob.id(), true, null)).isFalse();
        assertThat(regular.canBeEditedBy(null, true, WatchlistShareRole.EDITOR)).isFalse();

        assertThat(official.canBeEditedBy(alice.id(), true, WatchlistShareRole.EDITOR)).isFalse();
        assertThat(official.canBeEditedBy(bob.id(), true, WatchlistShareRole.EDITOR)).isFalse();
        assertThat(deleted.canBeEditedBy(alice.id(), false, null)).isFalse();
        assertThat(deleted.canBeEditedBy(bob.id(), true, WatchlistShareRole.EDITOR)).isFalse();

        assertThat(WatchlistShareRole.fromString("editor")).isEqualTo(WatchlistShareRole.EDITOR);
        assertThat(WatchlistShareRole.fromStringOrDefault(" ", WatchlistShareRole.VIEWER))
                .isEqualTo(WatchlistShareRole.VIEWER);
        assertThatThrownBy(() -> WatchlistShareRole.fromString("ADMIN"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void editorCanMutateItemsSyncPickerApplyMixerAndModerateSuggestionsWhileOwnerControlsMetadataAndLocks() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistRoomRepository roomRepo = new InMemoryWatchlistRoomRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem m1 = TestFixtures.movie("tt0133093", "The Matrix", "Wachowski", Genre.SCI_FI);
        MediaItem m2 = TestFixtures.movie("tt1160419", "Dune", "Villeneuve", Genre.SCI_FI);
        MediaItem m3 = TestFixtures.movie("tt0468569", "The Dark Knight", "Nolan", Genre.ACTION);
        MediaItem m4 = TestFixtures.movie("tt0111161", "Shawshank", "Darabont", Genre.DRAMA);
        mediaRepo.upsertAuthoritative(List.of(m1, m2, m3, m4));

        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);
        User carol = User.register("carol", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);
        userRepo.save(carol);

        Friendship aliceBob = Friendship.request(alice.id(), bob.id(), T0);
        aliceBob.accept(bob.id(), T0);
        friendshipRepo.save(aliceBob);

        Friendship aliceCarol = Friendship.request(alice.id(), carol.id(), T0);
        aliceCarol.accept(carol.id(), T0);
        friendshipRepo.save(aliceCarol);

        Watchlist shared = Watchlist.create(alice.id(), "Movie Night", List.of(m1.id()), T0);
        Watchlist bobSource = Watchlist.create(bob.id(), "Bob Picks", List.of(m3.id()), T0);
        watchlistRepo.save(shared);
        watchlistRepo.save(bobSource);

        ShareWatchlistWithFriendUseCase shareUseCase = new ShareWatchlistWithFriendUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, tx, CLOCK);
        shareUseCase.execute(alice.id(), shared.id(), bob.id(), WatchlistShareRole.EDITOR);
        shareUseCase.execute(alice.id(), shared.id(), carol.id(), WatchlistShareRole.VIEWER);

        AddWatchlistItemUseCase addItem = new AddWatchlistItemUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, mediaRepo, tx, CLOCK);
        RemoveWatchlistItemUseCase removeItem = new RemoveWatchlistItemUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, tx, CLOCK);
        BatchAddWatchlistItemsUseCase batchAdd = new BatchAddWatchlistItemsUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, mediaRepo, tx, CLOCK);
        BatchRemoveWatchlistItemsUseCase batchRemove = new BatchRemoveWatchlistItemsUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, tx, CLOCK);
        PatchWatchlistItemsUseCase patchItems = new PatchWatchlistItemsUseCase(batchAdd, batchRemove, tx);
        SyncMediaWatchlistMembershipUseCase syncMembership = new SyncMediaWatchlistMembershipUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, mediaRepo, tx, CLOCK);
        ExecuteWatchlistOperationUseCase executeOp = new ExecuteWatchlistOperationUseCase(
                watchlistRepo, subRepo, friendshipRepo, directShareRepo, virtualPort, null,
                mediaRepo, userRepo, reviewRepo, null, tx, CLOCK, RegionCode.of("ES"), ScoreSourcePreference.OMDB);

        assertThat(addItem.execute(bob.id(), shared.id(), m2.id())).isTrue();
        assertThat(removeItem.execute(bob.id(), shared.id(), m2.id())).isTrue();
        assertThat(patchItems.execute(bob.id(), shared.id(), List.of(m2.id()), List.of()).affectedMediaIds())
                .containsExactly(m2.id());

        List<WatchlistId> synced = syncMembership.execute(bob.id(), m4.id(), Set.of(shared.id(), bobSource.id()));
        assertThat(synced).containsExactlyInAnyOrder(shared.id(), bobSource.id());

        WatchlistOperationResult mixed = executeOp.execute(
                bob.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(bobSource.id())),
                        new OperationDestination.ExistingWatchlist(shared.id()),
                        Set.of()
                )
        );
        assertThat(mixed.addedMediaIds()).containsExactly(m3.id());
        assertThat(mixed.watchlist().canEdit()).isTrue();
        assertThat(mixed.watchlist().owned()).isFalse();
        assertThat(mixed.watchlist().ownerName()).isEqualTo("alice");

        assertThatThrownBy(() -> addItem.execute(carol.id(), shared.id(), m3.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> syncMembership.execute(carol.id(), m4.id(), Set.of(shared.id())))
                .isInstanceOf(ForbiddenException.class);

        CreateWatchlistSuggestionUseCase createSuggestion = new CreateWatchlistSuggestionUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, mediaRepo, userRepo, null, tx, CLOCK);
        CreateWatchlistCommentUseCase createComment = new CreateWatchlistCommentUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, userRepo, tx, CLOCK);
        GetWatchlistRoomUseCase getRoom = new GetWatchlistRoomUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, mediaRepo, userRepo);
        ResolveWatchlistSuggestionUseCase resolveSuggestion = new ResolveWatchlistSuggestionUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, userRepo, tx, CLOCK);
        DeleteWatchlistCommentUseCase deleteComment = new DeleteWatchlistCommentUseCase(
                watchlistRepo, roomRepo, userRepo, tx);
        WithdrawWatchlistSuggestionUseCase withdrawSuggestion = new WithdrawWatchlistSuggestionUseCase(
                watchlistRepo, roomRepo, userRepo, tx);
        SetWatchlistRoomsEnabledUseCase setRoomsEnabled = new SetWatchlistRoomsEnabledUseCase(
                watchlistRepo, userRepo, tx, CLOCK);

        removeItem.execute(bob.id(), shared.id(), m4.id());
        WatchlistRoomView.SuggestionItemView carolSuggestion = createSuggestion.execute(
                carol.id(), shared.id(), m4.id(), null, null, "Great classic");
        WatchlistRoomView.CommentItemView carolComment = createComment.execute(
                carol.id(), shared.id(), "Let us watch Friday");

        GetWatchlistLibraryUseCase libraryUseCase = new GetWatchlistLibraryUseCase(
                watchlistRepo, subRepo, pinRepo, tagRepo, virtualPort, userRepo, friendshipRepo, directShareRepo, roomRepo);
        WatchlistSummary bobSummary = libraryUseCase.execute(bob.id()).sharedWithMe().getFirst();
        assertThat(bobSummary.canEdit()).isTrue();
        assertThat(bobSummary.directShareRole()).isEqualTo(WatchlistShareRole.EDITOR);
        assertThat(bobSummary.pendingSuggestionCount()).isEqualTo(1);

        WatchlistSummary carolSummary = libraryUseCase.execute(carol.id()).sharedWithMe().getFirst();
        assertThat(carolSummary.canEdit()).isFalse();
        assertThat(carolSummary.directShareRole()).isEqualTo(WatchlistShareRole.VIEWER);
        assertThat(carolSummary.pendingSuggestionCount()).isEqualTo(0);

        WatchlistRoomView bobRoom = getRoom.execute(bob.id(), shared.id(), SuggestionStatus.PENDING, 20, 0, 20, 0);
        assertThat(bobRoom.canToggleRoom()).isFalse();
        assertThat(bobRoom.canModerate()).isFalse();
        assertThat(bobRoom.suggestions().getFirst().canModerate()).isTrue();
        assertThat(bobRoom.suggestions().getFirst().canWithdraw()).isFalse();
        assertThat(bobRoom.comments().getFirst().canDelete()).isFalse();

        ResolveWatchlistSuggestionUseCase.ResolutionResult accepted = resolveSuggestion.execute(
                bob.id(), shared.id(), carolSuggestion.id(), ResolveWatchlistSuggestionUseCase.Action.ACCEPT, false);
        assertThat(accepted.addedToWatchlist()).isTrue();
        assertThat(accepted.suggestion().status()).isEqualTo(SuggestionStatus.ACCEPTED);

        assertThatThrownBy(() -> resolveSuggestion.execute(
                carol.id(), shared.id(), carolSuggestion.id(), ResolveWatchlistSuggestionUseCase.Action.REOPEN, true))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> deleteComment.execute(bob.id(), shared.id(), carolComment.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> withdrawSuggestion.execute(bob.id(), shared.id(), carolSuggestion.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> setRoomsEnabled.execute(bob.id(), shared.id(), false))
                .isInstanceOf(ForbiddenException.class);

        RenameWatchlistUseCase rename = new RenameWatchlistUseCase(
                watchlistRepo, pinRepo, tagRepo, userRepo, tx, CLOCK);
        DeleteWatchlistUseCase deleteList = new DeleteWatchlistUseCase(watchlistRepo, subRepo, tx, CLOCK);
        assertThatThrownBy(() -> rename.execute(bob.id(), shared.id(), "Hijacked"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> deleteList.execute(bob.id(), shared.id()))
                .isInstanceOf(ForbiddenException.class);

        shareUseCase.updateRole(alice.id(), shared.id(), bob.id(), WatchlistShareRole.VIEWER);
        assertThatThrownBy(() -> addItem.execute(bob.id(), shared.id(), m1.id()))
                .isInstanceOf(ForbiddenException.class);

        shareUseCase.updateRole(alice.id(), shared.id(), bob.id(), WatchlistShareRole.EDITOR);
        assertThat(removeItem.execute(bob.id(), shared.id(), m4.id())).isTrue();

        RemoveFriendshipUseCase removeFriendship = new RemoveFriendshipUseCase(
                friendshipRepo, directShareRepo, watchlistRepo, pinRepo, subRepo, tx);
        removeFriendship.execute(alice.id(), bob.id());
        assertThatThrownBy(() -> addItem.execute(bob.id(), shared.id(), m4.id()))
                .isInstanceOf(ForbiddenException.class);
    }
}
