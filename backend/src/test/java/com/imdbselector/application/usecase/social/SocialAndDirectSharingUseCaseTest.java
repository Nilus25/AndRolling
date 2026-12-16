package com.imdbselector.application.usecase.social;

import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.FriendshipStatus;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryFriendshipRepository;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistDirectShareRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SocialAndDirectSharingUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void friendCodeNormalizesRejectsAmbiguousCharsAndGeneratesValidCodes() {
        FriendCode parsed = FriendCode.of(" abcd ef23 ");
        assertThat(parsed.value()).isEqualTo("ABCD-EF23");
        assertThat(FriendCode.tryParse("0000-1111")).isEmpty();
        assertThat(FriendCode.tryParse("OOII-ABCD")).isEmpty();
        assertThat(FriendCode.tryParse("SHORT")).isEmpty();

        FriendCode generated = FriendCode.generate(new SecureRandom());
        assertThat(generated.value()).matches("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}");
    }

    @Test
    void handlesDiscoveryUniform404AutoAcceptReciprocalAndCaps() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        User alice = User.register("Alice", "hash", T0);
        alice.changeFriendCode(FriendCode.of("AAAA-2222"));
        userRepo.save(alice);

        User bob = User.register("Bob", "hash", T0);
        bob.changeFriendCode(FriendCode.of("BBBB-3333"));
        userRepo.save(bob);

        User curator = User.create("AndRolling");
        userRepo.save(curator);

        SendFriendRequestUseCase sendRequest = new SendFriendRequestUseCase(userRepo, friendshipRepo, tx, CLOCK);

        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "nonexistent"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User or friend code not found");
        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "ZZZZ-9999"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User or friend code not found");
        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "AndRolling"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User or friend code not found");
        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "alice"))
                .isInstanceOf(IllegalArgumentException.class);

        SendFriendRequestUseCase.Result sent = sendRequest.execute(alice.id(), "bbbb3333");
        assertThat(sent.status()).isEqualTo(FriendshipStatus.PENDING);
        assertThat(sent.userId()).isEqualTo(bob.id());

        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "BOB"))
                .isInstanceOf(DuplicateResourceException.class);

        SendFriendRequestUseCase.Result autoAccepted = sendRequest.execute(bob.id(), "ALICE");
        assertThat(autoAccepted.status()).isEqualTo(FriendshipStatus.ACCEPTED);
        assertThat(friendshipRepo.areFriends(alice.id(), bob.id())).isTrue();

        assertThatThrownBy(() -> sendRequest.execute(alice.id(), "bob"))
                .isInstanceOf(DuplicateResourceException.class);

        for (int index = 0; index < SendFriendRequestUseCase.MAX_PENDING_SENT; index++) {
            User target = User.register("target_" + index, "hash", T0);
            userRepo.save(target);
            sendRequest.execute(alice.id(), target.name());
        }
        User overflowTarget = User.register("overflow_target", "hash", T0);
        userRepo.save(overflowTarget);
        assertThatThrownBy(() -> sendRequest.execute(alice.id(), overflowTarget.name()))
                .isInstanceOf(UnprocessableEntityException.class);
    }

    @Test
    void enforcesDirectSharingFriendsVisibilityLibraryDedupAndAtomicUnfriendCascade() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem m1 = TestFixtures.movie("tt0111161", "Shawshank", "Darabont", Genre.DRAMA);
        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);
        User stranger = User.register("stranger", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);
        userRepo.save(stranger);

        Watchlist alicePrivate = Watchlist.create(alice.id(), "Alice Private", List.of(m1.id()), T0);
        Watchlist aliceFriends = Watchlist.create(alice.id(), "Alice Friends", List.of(m1.id()), T0);
        aliceFriends.changeVisibility(WatchlistVisibility.FRIENDS, null, T0);
        Watchlist alicePublic = Watchlist.create(alice.id(), "Alice Public", List.of(m1.id()), T0);
        alicePublic.changeVisibility(WatchlistVisibility.PUBLIC, "PUBCODE123", T0);
        Watchlist bobPrivate = Watchlist.create(bob.id(), "Bob Private", List.of(m1.id()), T0);
        watchlistRepo.save(alicePrivate);
        watchlistRepo.save(aliceFriends);
        watchlistRepo.save(alicePublic);
        watchlistRepo.save(bobPrivate);

        ShareWatchlistWithFriendUseCase shareUseCase = new ShareWatchlistWithFriendUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, tx, CLOCK);
        PinWatchlistUseCase pinUseCase = new PinWatchlistUseCase(
                watchlistRepo, subRepo, pinRepo, friendshipRepo, directShareRepo, tx, CLOCK);
        GetWatchlistLibraryUseCase libraryUseCase = new GetWatchlistLibraryUseCase(
                watchlistRepo, subRepo, pinRepo, tagRepo, virtualPort, userRepo, friendshipRepo, directShareRepo);
        RemoveFriendshipUseCase removeFriendship = new RemoveFriendshipUseCase(
                friendshipRepo, directShareRepo, watchlistRepo, pinRepo, subRepo, tx);

        assertThatThrownBy(() -> shareUseCase.execute(alice.id(), alicePrivate.id(), bob.id()))
                .isInstanceOf(ForbiddenException.class);

        Friendship pair = Friendship.request(alice.id(), bob.id(), T0);
        pair.accept(bob.id(), T0);
        friendshipRepo.save(pair);

        shareUseCase.execute(alice.id(), alicePrivate.id(), bob.id());
        shareUseCase.execute(alice.id(), alicePublic.id(), bob.id());
        shareUseCase.execute(bob.id(), bobPrivate.id(), alice.id());
        subRepo.subscribe(bob.id(), alicePublic.id());

        pinUseCase.pin(bob.id(), alicePrivate.id());
        pinUseCase.pin(bob.id(), aliceFriends.id());
        pinUseCase.pin(bob.id(), alicePublic.id());
        pinUseCase.pin(alice.id(), bobPrivate.id());

        GetWatchlistLibraryUseCase.WatchlistLibrary bobLibrary = libraryUseCase.execute(bob.id());
        assertThat(bobLibrary.sharedWithMe()).extracting(s -> s.name())
                .containsExactlyInAnyOrder("Alice Private", "Alice Friends", "Alice Public");
        assertThat(bobLibrary.subscribed()).isEmpty();

        removeFriendship.execute(alice.id(), bob.id());

        assertThat(friendshipRepo.areFriends(alice.id(), bob.id())).isFalse();
        assertThat(directShareRepo.isDirectlySharedWith(alicePrivate.id(), bob.id())).isFalse();
        assertThat(directShareRepo.isDirectlySharedWith(bobPrivate.id(), alice.id())).isFalse();
        assertThat(pinRepo.isPinned(bob.id(), alicePrivate.id())).isFalse();
        assertThat(pinRepo.isPinned(bob.id(), aliceFriends.id())).isFalse();
        assertThat(pinRepo.isPinned(alice.id(), bobPrivate.id())).isFalse();
        assertThat(pinRepo.isPinned(bob.id(), alicePublic.id())).isTrue();

        GetWatchlistLibraryUseCase.WatchlistLibrary bobLibraryAfter = libraryUseCase.execute(bob.id());
        assertThat(bobLibraryAfter.sharedWithMe()).isEmpty();
        assertThat(bobLibraryAfter.subscribed()).extracting(s -> s.name()).containsExactly("Alice Public");
    }

    @Test
    void enforcesStrictPerWatchlistAclForCreatorReviewIncludingGuestsOnPublicLists() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();

        MediaItem inList = TestFixtures.movie("tt0133093", "The Matrix", "Wachowski", Genre.SCI_FI);
        MediaItem ratingOnlyMovie = TestFixtures.movie("tt0111161", "Shawshank", "Darabont", Genre.DRAMA);
        MediaItem outsideList = TestFixtures.movie("tt0468569", "The Dark Knight", "Nolan", Genre.ACTION);
        mediaRepo.upsertAuthoritative(List.of(inList, ratingOnlyMovie, outsideList));

        User alice = User.register("alice", "hash", T0);
        User bob = User.register("bob", "hash", T0);
        User stranger = User.register("stranger", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);
        userRepo.save(stranger);

        reviewRepo.upsertUserRatingAndAdjustAggregate(alice.id(), inList.id(), Rating.of("9.5"), T0);
        reviewRepo.saveReview(new Review(
                ReviewId.random(),
                alice.id(),
                inList.id(),
                Rating.of("9.5"),
                new ReviewText("Still iconic."),
                LocalDate.of(2026, 12, 1),
                T0,
                T0
        ));
        reviewRepo.upsertUserRatingAndAdjustAggregate(alice.id(), ratingOnlyMovie.id(), Rating.of("8.8"), T0);
        reviewRepo.upsertUserRatingAndAdjustAggregate(alice.id(), outsideList.id(), Rating.of("9.0"), T0);

        Watchlist publicList = Watchlist.create(alice.id(), "Public Sci-Fi", List.of(inList.id(), ratingOnlyMovie.id()), T0);
        publicList.changeVisibility(WatchlistVisibility.PUBLIC, "CODE123", T0);
        Watchlist friendsList = Watchlist.create(alice.id(), "Friends Only", List.of(inList.id()), T0);
        friendsList.changeVisibility(WatchlistVisibility.FRIENDS, null, T0);
        Watchlist privateList = Watchlist.create(alice.id(), "Private Direct", List.of(inList.id()), T0);
        Watchlist officialList = Watchlist.createOfficial(alice.id(), "Official", List.of(inList.id()), T0);
        watchlistRepo.save(publicList);
        watchlistRepo.save(friendsList);
        watchlistRepo.save(privateList);
        watchlistRepo.save(officialList);

        GetWatchlistCreatorReviewUseCase useCase = new GetWatchlistCreatorReviewUseCase(
                watchlistRepo, friendshipRepo, directShareRepo, reviewRepo, userRepo);

        Optional<WatchlistCreatorReview> guestReview = useCase.execute(null, publicList.id(), inList.id());
        assertThat(guestReview).isPresent();
        assertThat(guestReview.get().creatorName()).isEqualTo("alice");
        assertThat(guestReview.get().rating()).isEqualByComparingTo("9.5");
        assertThat(guestReview.get().reviewText()).isEqualTo("Still iconic.");

        Optional<WatchlistCreatorReview> ratingOnly = useCase.execute(null, publicList.id(), ratingOnlyMovie.id());
        assertThat(ratingOnly).isPresent();
        assertThat(ratingOnly.get().rating()).isEqualByComparingTo("8.8");
        assertThat(ratingOnly.get().reviewText()).isNull();

        assertThatThrownBy(() -> useCase.execute(null, publicList.id(), outsideList.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> useCase.execute(stranger.id(), friendsList.id(), inList.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> useCase.execute(null, friendsList.id(), inList.id()))
                .isInstanceOf(ForbiddenException.class);
        assertThat(useCase.execute(null, officialList.id(), inList.id())).isEmpty();

        Friendship pair = Friendship.request(alice.id(), bob.id(), T0);
        pair.accept(bob.id(), T0);
        friendshipRepo.save(pair);

        assertThat(useCase.execute(bob.id(), friendsList.id(), inList.id())).isPresent();
        assertThatThrownBy(() -> useCase.execute(bob.id(), privateList.id(), inList.id()))
                .isInstanceOf(ForbiddenException.class);

        directShareRepo.share(new com.imdbselector.domain.model.DirectWatchlistShare(
                privateList.id(), bob.id(), alice.id(), T0));
        assertThat(useCase.execute(bob.id(), privateList.id(), inList.id())).isPresent();
    }
}
