package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.admin.DeleteOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.ListRoomModerationItemsAdminUseCase;
import com.imdbselector.application.usecase.admin.ModerateRoomCommentAdminUseCase;
import com.imdbselector.application.usecase.admin.ModerateRoomSuggestionAdminUseCase;
import com.imdbselector.application.usecase.social.RemoveFriendshipUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryFriendshipRepository;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistRoomUseCasesTest {
    private static final Instant T0 = Instant.parse("2026-12-16T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void enforcesVisibilityAccessGuestReadOnlyVotingModerationUnfriendRetentionAndCleanup() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistRoomRepository roomRepo = new InMemoryWatchlistRoomRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = TestFixtures.movie("tt0133093", "The Matrix", "Wachowski", Genre.SCI_FI);
        MediaItem dune = TestFixtures.movie("tt1160419", "Dune", "Villeneuve", Genre.SCI_FI);
        MediaItem arrival = TestFixtures.movie("tt2543164", "Arrival", "Villeneuve", Genre.SCI_FI);
        mediaRepo.upsertAuthoritative(List.of(matrix, dune, arrival));

        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);
        User stranger = User.register("stranger", "hash", T0);
        User admin = User.register("admin", "hash", T0);
        admin.changeRole(UserRole.ADMIN);
        userRepo.save(alice);
        userRepo.save(bob);
        userRepo.save(stranger);
        userRepo.save(admin);

        Friendship friendship = Friendship.request(alice.id(), bob.id(), T0);
        friendship.accept(bob.id(), T0.plusSeconds(5));
        friendshipRepo.save(friendship);

        Watchlist publicList = Watchlist.create(alice.id(), "Public Sci-Fi", List.of(matrix.id()), T0);
        publicList.changeVisibility(WatchlistVisibility.PUBLIC, "PUB1", T0);
        watchlistRepo.save(publicList);

        Watchlist friendsList = Watchlist.create(alice.id(), "Friends Sci-Fi", List.of(matrix.id()), T0);
        friendsList.changeVisibility(WatchlistVisibility.FRIENDS, null, T0);
        watchlistRepo.save(friendsList);

        Watchlist directPrivate = Watchlist.create(alice.id(), "Direct Private", List.of(matrix.id()), T0);
        watchlistRepo.save(directPrivate);
        directShareRepo.share(new DirectWatchlistShare(directPrivate.id(), bob.id(), alice.id(), T0));

        Watchlist officialList = Watchlist.createOfficial(admin.id(), "Official Sci-Fi", List.of(matrix.id()), T0);
        watchlistRepo.save(officialList);

        GetWatchlistRoomUseCase getRoom = new GetWatchlistRoomUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, mediaRepo, userRepo);
        CreateWatchlistSuggestionUseCase createSuggestion = new CreateWatchlistSuggestionUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, mediaRepo, userRepo, null, tx, CLOCK);
        ToggleSuggestionVoteUseCase toggleVote = new ToggleSuggestionVoteUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, tx, CLOCK);
        ResolveWatchlistSuggestionUseCase resolveSuggestion = new ResolveWatchlistSuggestionUseCase(
                watchlistRepo, roomRepo, userRepo, tx, CLOCK);
        WithdrawWatchlistSuggestionUseCase withdrawSuggestion = new WithdrawWatchlistSuggestionUseCase(
                watchlistRepo, roomRepo, userRepo, tx);
        CreateWatchlistCommentUseCase createComment = new CreateWatchlistCommentUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, userRepo, tx, CLOCK);
        UpdateWatchlistCommentUseCase updateComment = new UpdateWatchlistCommentUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, roomRepo, userRepo, tx, CLOCK);
        DeleteWatchlistCommentUseCase deleteComment = new DeleteWatchlistCommentUseCase(
                watchlistRepo, roomRepo, userRepo, tx);
        SetWatchlistRoomsEnabledUseCase setRoomsEnabled = new SetWatchlistRoomsEnabledUseCase(
                watchlistRepo, userRepo, tx, CLOCK);

        WatchlistRoomView guestView = getRoom.execute(null, publicList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0);
        assertThat(guestView.canContribute()).isFalse();
        assertThat(guestView.roomsEnabled()).isTrue();
        assertThatThrownBy(() -> getRoom.execute(null, friendsList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> getRoom.execute(stranger.id(), friendsList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> getRoom.execute(stranger.id(), directPrivate.id(), SuggestionStatus.PENDING, 50, 0, 50, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThat(getRoom.execute(bob.id(), directPrivate.id(), SuggestionStatus.PENDING, 50, 0, 50, 0).canContribute())
                .isTrue();

        assertThatThrownBy(() -> createSuggestion.execute(bob.id(), publicList.id(), matrix.id(), null, null, "Already in"))
                .isInstanceOf(DuplicateResourceException.class);

        WatchlistRoomView.SuggestionItemView duneSug = createSuggestion.execute(
                bob.id(), publicList.id(), dune.id(), null, null, "Desert classic");
        assertThat(duneSug.voteCount()).isEqualTo(1);
        assertThat(duneSug.viewerVoted()).isTrue();

        assertThatThrownBy(() -> createSuggestion.execute(stranger.id(), publicList.id(), dune.id(), null, null, "Dup"))
                .isInstanceOf(DuplicateResourceException.class);

        WatchlistRoomRepository.VoteToggleResult aliceVote = toggleVote.execute(alice.id(), publicList.id(), duneSug.id());
        assertThat(aliceVote.voted()).isTrue();
        assertThat(aliceVote.voteCount()).isEqualTo(2);

        WatchlistRoomRepository.VoteToggleResult aliceUnvote = toggleVote.execute(alice.id(), publicList.id(), duneSug.id());
        assertThat(aliceUnvote.voted()).isFalse();
        assertThat(aliceUnvote.voteCount()).isEqualTo(1);

        assertThatThrownBy(() -> resolveSuggestion.execute(
                bob.id(), publicList.id(), duneSug.id(), ResolveWatchlistSuggestionUseCase.Action.ACCEPT, false))
                .isInstanceOf(ForbiddenException.class);

        ResolveWatchlistSuggestionUseCase.ResolutionResult accepted = resolveSuggestion.execute(
                alice.id(), publicList.id(), duneSug.id(), ResolveWatchlistSuggestionUseCase.Action.ACCEPT, false);
        assertThat(accepted.addedToWatchlist()).isTrue();
        assertThat(watchlistRepo.findById(publicList.id()).orElseThrow().mediaItemIds()).contains(dune.id());

        ResolveWatchlistSuggestionUseCase.ResolutionResult reopened = resolveSuggestion.execute(
                alice.id(), publicList.id(), duneSug.id(), ResolveWatchlistSuggestionUseCase.Action.REOPEN, true);
        assertThat(reopened.removedFromWatchlist()).isTrue();
        assertThat(reopened.suggestion().status()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(watchlistRepo.findById(publicList.id()).orElseThrow().mediaItemIds()).doesNotContain(dune.id());

        WatchlistRoomView.CommentItemView bobComment = createComment.execute(bob.id(), friendsList.id(), "Great friend list");
        WatchlistRoomView.CommentItemView editedComment = updateComment.execute(
                bob.id(), friendsList.id(), bobComment.id(), "Great friend list updated");
        assertThat(editedComment.edited()).isTrue();
        assertThatThrownBy(() -> updateComment.execute(alice.id(), friendsList.id(), bobComment.id(), "Tamper"))
                .isInstanceOf(ForbiddenException.class);

        setRoomsEnabled.execute(alice.id(), friendsList.id(), false);
        assertThatThrownBy(() -> createComment.execute(bob.id(), friendsList.id(), "Closed room"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(getRoom.execute(bob.id(), friendsList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0).roomsEnabled())
                .isFalse();

        RemoveFriendshipUseCase removeFriendship = new RemoveFriendshipUseCase(
                friendshipRepo, directShareRepo, watchlistRepo, pinRepo, subRepo, tx);
        removeFriendship.execute(alice.id(), bob.id());
        assertThatThrownBy(() -> getRoom.execute(bob.id(), friendsList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThat(getRoom.execute(alice.id(), friendsList.id(), SuggestionStatus.PENDING, 50, 0, 50, 0).comments())
                .hasSize(1);
        deleteComment.execute(alice.id(), friendsList.id(), bobComment.id());
        assertThat(roomRepo.countCommentsByWatchlist(friendsList.id())).isZero();

        WatchlistRoomView.SuggestionItemView officialSug = createSuggestion.execute(
                bob.id(), officialList.id(), arrival.id(), null, null, "Belongs in official");
        WatchlistRoomView.CommentItemView officialCom = createComment.execute(
                bob.id(), officialList.id(), "Nice official list");

        ListRoomModerationItemsAdminUseCase adminQueue = new ListRoomModerationItemsAdminUseCase(
                userRepo, watchlistRepo, roomRepo, mediaRepo);
        ModerateRoomSuggestionAdminUseCase adminModSug = new ModerateRoomSuggestionAdminUseCase(
                userRepo, watchlistRepo, roomRepo, resolveSuggestion, tx);
        ModerateRoomCommentAdminUseCase adminModCom = new ModerateRoomCommentAdminUseCase(
                userRepo, roomRepo, tx);

        assertThatThrownBy(() -> adminQueue.execute(bob.id(), null, null, 20, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThat(adminQueue.execute(admin.id(), null, null, 20, 0).suggestions()).isNotEmpty();

        ResolveWatchlistSuggestionUseCase.ResolutionResult officialAccepted = adminModSug.resolveOfficial(
                admin.id(), officialSug.id(), ResolveWatchlistSuggestionUseCase.Action.ACCEPT);
        assertThat(officialAccepted.addedToWatchlist()).isTrue();
        assertThat(watchlistRepo.findById(officialList.id()).orElseThrow().mediaItemIds()).contains(arrival.id());

        adminModCom.delete(admin.id(), officialCom.id());
        assertThat(roomRepo.countCommentsByWatchlist(officialList.id())).isZero();

        WatchlistRoomView.SuggestionItemView strangerSug = createSuggestion.execute(
                stranger.id(), publicList.id(), arrival.id(), null, null, "Also great");
        withdrawSuggestion.execute(stranger.id(), publicList.id(), strangerSug.id());

        DeleteUserUseCase deleteUser = new DeleteUserUseCase(
                userRepo, watchlistRepo, subRepo, reviewRepo, friendshipRepo, directShareRepo, roomRepo, tx);
        deleteUser.execute(bob.id());
        assertThat(roomRepo.findSuggestionsByAuthor(bob.id(), 50, 0)).isEmpty();

        DeleteOfficialWatchlistUseCase deleteOfficial = new DeleteOfficialWatchlistUseCase(
                userRepo, watchlistRepo, subRepo, roomRepo, tx);
        deleteOfficial.execute(admin.id(), officialList.id());
        assertThat(watchlistRepo.findById(officialList.id())).isEmpty();

        publicList.softDelete(T0.minus(Duration.ofDays(31)));
        watchlistRepo.save(publicList);
        PurgeDeletedWatchlistsUseCase purge = new PurgeDeletedWatchlistsUseCase(
                watchlistRepo, subRepo, pinRepo, tagRepo, directShareRepo, roomRepo, tx, CLOCK, Duration.ofDays(30));
        assertThat(purge.execute()).isEqualTo(1);
    }
}
