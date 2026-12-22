package com.imdbselector.application.usecase.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationCommand;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationResult;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.UserTagVote;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.in.http.dto.UserDtos;
import com.imdbselector.testdoubles.InMemoryFriendshipRepository;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryUserTagVoteRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistDirectShareRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistLikeRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRoomRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountBackupRoundTripTest {
    private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(T0, ZoneOffset.UTC);
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void fullAccountRoundTripRebuildsUserAndSupportsMergeOverwriteAndSecurityGuards() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository(
                Tag.curatedSystem(TagSlug.of("sci-fi"), "Sci-Fi"),
                Tag.curatedSystem(TagSlug.of("cyberpunk"), "Cyberpunk")
        );
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        NoopTransactionPort noopTx = new NoopTransactionPort();

        MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).originalTitle("The Matrix")
                .director("Wachowski").releaseYear(new ReleaseYear(1999))
                .imdbRating(Rating.of("8.7")).imdbVotes(2_000_000)
                .tmdbRating(Rating.of("8.2")).tmdbVotes(25_000).runtimeMinutes(136)
                .originalLanguage("en").originCountry("US").rated("R")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        MediaItem sever = MediaItem.builder(MediaId.random(), "Severance", MediaType.TV_SERIES)
                .tmdbId(95396L).originalTitle("Severance")
                .director("Dan Erickson").releaseYear(new ReleaseYear(2022))
                .tmdbRating(Rating.of("8.4")).tmdbVotes(5_000).runtimeMinutes(50)
                .originalLanguage("en").originCountry("US").rated("TV-MA")
                .genres(Set.of(Genre.DRAMA)).source(MetadataSource.TMDB).build();
        MediaItem dune = MediaItem.builder(MediaId.random(), "Dune", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1160419")).tmdbId(438631L).originalTitle("Dune")
                .director("Denis Villeneuve").releaseYear(new ReleaseYear(2021))
                .imdbRating(Rating.of("8.0")).imdbVotes(900_000)
                .tmdbRating(Rating.of("7.8")).tmdbVotes(14_000).runtimeMinutes(155)
                .originalLanguage("en").originCountry("US").rated("PG-13")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrix, sever, dune));

        User alice = User.register("alice", "hash", T0);
        alice.changeQueryFlavor(QueryFlavor.CINEPHILE);
        alice.changeWatchRegion(RegionCode.of("ES"));
        alice.replaceSubscriptions(Set.of(UserSubscription.of(8, "ES"), UserSubscription.of(337, "ES")));
        alice.markAsSeen(matrix.id());
        alice.startProgress(sever);
        userRepo.save(alice);

        User communityOwner = User.register("curator", "hash", T0);
        userRepo.save(communityOwner);

        Watchlist publicCommunity = Watchlist.create(communityOwner.id(), "Community Gems", List.of(dune.id()), T0);
        publicCommunity.changeVisibility(WatchlistVisibility.PUBLIC, "PUB123", T0);
        watchlistRepo.save(publicCommunity);

        Watchlist privateCommunity = Watchlist.create(communityOwner.id(), "Curator Secret", List.of(matrix.id()), T0);
        watchlistRepo.save(privateCommunity);

        subRepo.subscribe(alice.id(), publicCommunity.id());
        pinRepo.pin(new WatchlistPin(alice.id(), publicCommunity.id(), T0));

        Watchlist aliceOwned = Watchlist.create(alice.id(), "Sci-Fi Classics", List.of(matrix.id(), sever.id()), T0);
        aliceOwned.changeVisibility(WatchlistVisibility.PUBLIC, "ALICEPUB", T0);
        watchlistRepo.save(aliceOwned);
        tagRepo.replaceTags(
                aliceOwned.id(),
                List.of(TagSlug.of("sci-fi"), TagSlug.of("cyberpunk")),
                List.of(new TagLink(TagSlug.of("sci-fi"), TagSlug.of("cyberpunk")))
        );
        pinRepo.pin(new WatchlistPin(alice.id(), aliceOwned.id(), T0));

        Watchlist trashed = Watchlist.create(alice.id(), "Deleted Trash", List.of(dune.id()), T0);
        trashed.softDelete(T0);
        watchlistRepo.save(trashed);

        reviewRepo.upsertUserRatingAndAdjustAggregate(alice.id(), dune.id(), Rating.ofOneDecimal(new BigDecimal("9.5")), T0);
        String longReviewNote = "Rewatched in 4K. " + "Superb sci-fi filmmaking. ".repeat(100);
        reviewRepo.saveReview(Review.create(
                alice.id(), matrix.id(), Rating.ofOneDecimal(new BigDecimal("9.0")),
                new ReviewText(longReviewNote), LocalDate.of(2026, 11, 20), T0
        ));
        tagVoteRepo.upsertVote(alice.id(), matrix.id(), TagSlug.of("cyberpunk"), (short) 1);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo, FIXED_CLOCK
        );
        UserExportData exported = exportUseCase.execute(alice.id());
        UserDtos.UserExportResponse exportDto = UserDtos.UserExportResponse.from(exported);

        String json = MAPPER.writeValueAsString(exportDto);
        assertThat(json).doesNotContain("Deleted Trash");
        assertThat(json).doesNotContain("overview");

        UserDtos.UserBackupImportPayload payload = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class);
        UserBackupDocument doc = payload.toDocument();

        User bob = User.register("bob", "hash", T0);
        bob.markAsSeen(dune.id());
        reviewRepo.upsertUserRatingAndAdjustAggregate(bob.id(), dune.id(), Rating.ofOneDecimal(new BigDecimal("6.0")), T0);
        Watchlist bobConflicting = Watchlist.create(bob.id(), "sci-fi classics", List.of(dune.id()), T0);
        watchlistRepo.save(bobConflicting);
        userRepo.save(bob);

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                mediaRepo, null, noopTx, FIXED_CLOCK
        );

        AccountImportReport mergePreview = importUseCase.preview(bob.id(), doc, false);
        assertThat(mergePreview.dryRun()).isTrue();
        assertThat(mergePreview.preferencesWillUpdate()).isTrue();
        assertThat(mergePreview.streamingSubscriptionsToAdd()).isEqualTo(2);
        assertThat(mergePreview.watchlistsToCreate()).isEqualTo(0);
        assertThat(mergePreview.watchlistsToMerge()).isEqualTo(1);
        assertThat(mergePreview.watchStatusToAdd()).isEqualTo(2);
        assertThat(mergePreview.ratingsToAdd()).isEqualTo(0);
        assertThat(mergePreview.reviewsToAdd()).isEqualTo(1);
        assertThat(mergePreview.subscriptionsToAdd()).isEqualTo(1);
        assertThat(mergePreview.pinsToAdd()).isEqualTo(2);
        assertThat(mergePreview.tagVotesToApply()).isEqualTo(1);
        assertThat(mergePreview.unresolvedTitles()).isEmpty();

        AccountImportReport mergeApplied = importUseCase.execute(bob.id(), doc, false);
        assertThat(mergeApplied.dryRun()).isFalse();

        User bobAfterMerge = userRepo.findById(bob.id()).orElseThrow();
        assertThat(bobAfterMerge.queryFlavor()).isEqualTo(QueryFlavor.CINEPHILE);
        assertThat(bobAfterMerge.watchRegion()).isEqualTo(RegionCode.of("ES"));
        assertThat(bobAfterMerge.subscriptions()).containsExactlyInAnyOrder(
                UserSubscription.of(8, "ES"), UserSubscription.of(337, "ES"));
        assertThat(bobAfterMerge.hasSeen(matrix.id())).isTrue();
        assertThat(bobAfterMerge.hasSeen(dune.id())).isTrue();
        assertThat(bobAfterMerge.isInProgress(sever.id())).isTrue();
        assertThat(reviewRepo.findUserRating(bob.id(), dune.id()).orElseThrow().rating().value())
                .isEqualByComparingTo(new BigDecimal("6.0"));
        assertThat(reviewRepo.findReviewsByUser(bob.id(), 50, 0)).hasSize(1);
        assertThat(tagVoteRepo.findByUser(bob.id()))
                .containsExactly(new UserTagVote(matrix.id(), TagSlug.of("cyberpunk"), (short) 1));

        Watchlist mergedWatchlist = watchlistRepo.findById(bobConflicting.id()).orElseThrow();
        assertThat(mergedWatchlist.mediaItemIds()).containsExactlyInAnyOrder(dune.id(), matrix.id(), sever.id());
        assertThat(mergedWatchlist.visibility()).isEqualTo(WatchlistVisibility.PRIVATE);
        assertThat(tagRepo.findTagsByWatchlistId(mergedWatchlist.id())).hasSize(2);
        assertThat(pinRepo.findPinnedWatchlistIds(bob.id())).containsExactlyInAnyOrder(
                mergedWatchlist.id(), publicCommunity.id());

        AccountImportReport idempotentPreview = importUseCase.preview(bob.id(), doc, false);
        assertThat(idempotentPreview.reviewsSkippedAsDuplicate()).isEqualTo(1);
        assertThat(idempotentPreview.reviewsToAdd()).isEqualTo(0);
        assertThat(idempotentPreview.watchStatusToAdd()).isEqualTo(0);
        assertThat(idempotentPreview.ratingsToAdd()).isEqualTo(0);
        assertThat(idempotentPreview.pinsToAdd()).isEqualTo(0);
        assertThat(idempotentPreview.tagVotesToApply()).isEqualTo(0);

        AccountImportReport overwriteResult = importUseCase.execute(bob.id(), doc, true);
        assertThat(overwriteResult.watchlistsToOverwrite()).isEqualTo(1);
        assertThat(overwriteResult.ratingsToUpdate()).isEqualTo(1);
        Watchlist overwrittenWatchlist = watchlistRepo.findById(bobConflicting.id()).orElseThrow();
        assertThat(overwrittenWatchlist.mediaItemIds()).containsExactly(matrix.id(), sever.id());
        assertThat(overwrittenWatchlist.visibility()).isEqualTo(WatchlistVisibility.PUBLIC);
        assertThat(reviewRepo.findUserRating(bob.id(), dune.id()).orElseThrow().rating().value())
                .isEqualByComparingTo(new BigDecimal("9.5"));

        UserBackupDocument maliciousSubDoc = new UserBackupDocument(
                2,
                T0,
                "attacker",
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(new UserBackupDocument.SubscribedWatchlistEntry(
                        privateCommunity.id().value(), "Secret", "curator", true)),
                List.of()
        );
        AccountImportReport attackerReport = importUseCase.execute(bob.id(), maliciousSubDoc, false);
        assertThat(attackerReport.subscriptionsToAdd()).isEqualTo(0);
        assertThat(subRepo.isSubscribed(bob.id(), privateCommunity.id())).isFalse();
        assertThat(pinRepo.isPinned(bob.id(), privateCommunity.id())).isFalse();

        UserBackupDocument unsupportedVersion = new UserBackupDocument(
                99, T0, "bob", null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        assertThatThrownBy(() -> importUseCase.preview(bob.id(), unsupportedVersion, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("schemaVersion");
    }

    @Test
    void respectsMaxPinsLimitDuringRestoreWithoutFailingTransaction() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();

        User user = User.register("pinuser", "hash", T0);
        userRepo.save(user);

        for (int i = 1; i <= PinWatchlistUseCase.MAX_PINS_PER_USER; i++) {
            Watchlist existing = Watchlist.create(user.id(), "Existing " + i, List.of(), T0);
            watchlistRepo.save(existing);
            pinRepo.pin(new WatchlistPin(user.id(), existing.id(), T0));
        }

        MediaItem m = MediaItem.builder(MediaId.random(), "Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).director("Wachowski")
                .releaseYear(new ReleaseYear(1999)).imdbRating(Rating.of("8.7"))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.CSV).build();
        mediaRepo.upsertAuthoritative(List.of(m));

        UserBackupDocument doc = new UserBackupDocument(
                2,
                T0,
                "pinuser",
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(new UserBackupDocument.WatchlistEntry(
                        "Extra Pinned", "PRIVATE", true, List.of(), List.of(), List.of(TitleRef.from(m)))),
                List.of(),
                List.of()
        );

        ImportUserDataUseCase useCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                mediaRepo, null, new NoopTransactionPort(), FIXED_CLOCK
        );

        AccountImportReport result = useCase.execute(user.id(), doc, false);
        assertThat(result.watchlistsToCreate()).isEqualTo(1);
        assertThat(result.pinsToAdd()).isEqualTo(0);
        assertThat(result.pinsSkippedDueToLimit()).isEqualTo(1);
        assertThat(pinRepo.countPinnedByUser(user.id())).isEqualTo(PinWatchlistUseCase.MAX_PINS_PER_USER);
    }

    @Test
    void f16CreatedAndAugmentedWatchlistsRoundTripCleanlyInAccountBackup() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort virtualPort =
                new com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort();
        NoopTransactionPort tx = new NoopTransactionPort();

        User user = User.register("mixer_user", "hash", T0);
        userRepo.save(user);

        MediaItem m1 = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).originalTitle("The Matrix")
                .director("Wachowski").releaseYear(new ReleaseYear(1999))
                .imdbRating(Rating.of("8.7")).imdbVotes(2_000_000)
                .tmdbRating(Rating.of("8.2")).tmdbVotes(25_000).runtimeMinutes(136)
                .originalLanguage("en").originCountry("US").rated("R")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        MediaItem m2 = MediaItem.builder(MediaId.random(), "Dune", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1160419")).tmdbId(438631L).originalTitle("Dune")
                .director("Denis Villeneuve").releaseYear(new ReleaseYear(2021))
                .imdbRating(Rating.of("8.0")).imdbVotes(900_000)
                .tmdbRating(Rating.of("7.8")).tmdbVotes(14_000).runtimeMinutes(155)
                .originalLanguage("en").originCountry("US").rated("PG-13")
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(m1, m2));

        Watchlist sourceA = Watchlist.create(user.id(), "Source A", List.of(m1.id()), T0);
        Watchlist sourceB = Watchlist.create(user.id(), "Source B", List.of(m2.id()), T0);
        watchlistRepo.save(sourceA);
        watchlistRepo.save(sourceB);

        ExecuteWatchlistOperationUseCase exec = new ExecuteWatchlistOperationUseCase(
                watchlistRepo, subRepo, virtualPort, null, mediaRepo, userRepo, reviewRepo, null,
                tx, FIXED_CLOCK, RegionCode.of("ES"), com.imdbselector.domain.valueobject.ScoreSourcePreference.OMDB
        );
        WatchlistOperationResult unionResult = exec.execute(
                user.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.BinarySetOp(
                                WatchlistOperationMode.UNION,
                                new WatchlistTarget.Persisted(sourceA.id()),
                                new WatchlistTarget.Persisted(sourceB.id())
                        ),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Mixed Sci-Fi")),
                        Set.of()
                )
        );
        assertThat(unionResult.watchlist().itemCount()).isEqualTo(2);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo, FIXED_CLOCK);
        UserExportData exported = exportUseCase.execute(user.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument backupDoc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        User restoredUser = User.register("restored_mixer", "hash", T0);
        userRepo.save(restoredUser);
        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo, mediaRepo, null, tx, FIXED_CLOCK);
        AccountImportReport report = importUseCase.execute(restoredUser.id(), backupDoc, false);
        assertThat(report.watchlistsToCreate()).isEqualTo(3);

        Watchlist restoredMixed = watchlistRepo.findByOwnerAndName(restoredUser.id(), "Mixed Sci-Fi").orElseThrow();
        assertThat(restoredMixed.mediaItemIds()).containsExactlyInAnyOrder(m1.id(), m2.id());
    }

    @Test
    void f24FriendCodeFriendsAndDirectSharesRoundTripWithConsentPreservation() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).originalTitle("The Matrix")
                .director("Wachowski").releaseYear(new ReleaseYear(1999))
                .imdbRating(Rating.of("8.7")).imdbVotes(2_000_000)
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrix));

        User alice = User.register("alice", "hash", T0);
        alice.changeFriendCode(FriendCode.of("ABCD-EF23"));
        userRepo.save(alice);

        User bob = User.register("bob", "hash", T0);
        bob.changeFriendCode(FriendCode.of("BCDE-FG34"));
        userRepo.save(bob);

        User carol = User.register("carol", "hash", T0);
        carol.changeFriendCode(FriendCode.of("CDEF-GH45"));
        userRepo.save(carol);

        Friendship aliceBob = Friendship.request(alice.id(), bob.id(), T0);
        aliceBob.accept(bob.id(), T0.plusSeconds(10));
        friendshipRepo.save(aliceBob);

        Friendship aliceCarol = Friendship.request(alice.id(), carol.id(), T0);
        aliceCarol.accept(carol.id(), T0.plusSeconds(20));
        friendshipRepo.save(aliceCarol);

        Watchlist secretGems = Watchlist.create(alice.id(), "Secret Gems", List.of(matrix.id()), T0);
        watchlistRepo.save(secretGems);
        Watchlist friendsList = Watchlist.create(alice.id(), "Friday Night", List.of(matrix.id()), T0);
        friendsList.changeVisibility(WatchlistVisibility.FRIENDS, null, T0);
        watchlistRepo.save(friendsList);

        directShareRepo.share(new DirectWatchlistShare(
                secretGems.id(), bob.id(), alice.id(), WatchlistShareRole.EDITOR, T0));
        directShareRepo.share(new DirectWatchlistShare(
                secretGems.id(), carol.id(), alice.id(), WatchlistShareRole.VIEWER, T0));

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, FIXED_CLOCK
        );
        UserExportData exported = exportUseCase.execute(alice.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument backupDoc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        assertThat(backupDoc.friendCode()).isEqualTo("ABCD-EF23");
        assertThat(backupDoc.friends()).containsExactly("bob", "carol");
        assertThat(backupDoc.directWatchlistShares()).hasSize(2);

        userRepo.deleteById(alice.id());
        friendshipRepo.deleteAllForUser(alice.id());
        directShareRepo.deleteAllForUser(alice.id());
        watchlistRepo.deleteById(secretGems.id());
        watchlistRepo.deleteById(friendsList.id());

        User restoredAlice = User.register("alice_rebuilt", "hash", T0.plusSeconds(60));
        userRepo.save(restoredAlice);
        friendshipRepo.save(Friendship.request(bob.id(), restoredAlice.id(), T0.plusSeconds(65)));

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, mediaRepo, null, tx, FIXED_CLOCK
        );
        AccountImportReport report = importUseCase.execute(restoredAlice.id(), backupDoc, false);

        assertThat(report.friendsAccepted()).isEqualTo(1);
        assertThat(report.friendRequestsSent()).isEqualTo(1);
        assertThat(report.directSharesAdded()).isEqualTo(1);
        assertThat(report.directSharesSkipped()).isEqualTo(1);

        User reloaded = userRepo.findById(restoredAlice.id()).orElseThrow();
        assertThat(reloaded.friendCode()).isEqualTo(FriendCode.of("ABCD-EF23"));
        assertThat(friendshipRepo.areFriends(restoredAlice.id(), bob.id())).isTrue();
        assertThat(friendshipRepo.findBetween(restoredAlice.id(), carol.id()))
                .isPresent()
                .get()
                .extracting(Friendship::isPending)
                .isEqualTo(true);

        Watchlist restoredSecret = watchlistRepo.findByOwnerAndName(restoredAlice.id(), "Secret Gems").orElseThrow();
        Watchlist restoredFriends = watchlistRepo.findByOwnerAndName(restoredAlice.id(), "Friday Night").orElseThrow();
        assertThat(restoredFriends.visibility()).isEqualTo(WatchlistVisibility.FRIENDS);
        assertThat(directShareRepo.isDirectlySharedWith(restoredSecret.id(), bob.id())).isTrue();
        assertThat(directShareRepo.findRole(restoredSecret.id(), bob.id())).contains(WatchlistShareRole.EDITOR);
        assertThat(directShareRepo.isDirectlySharedWith(restoredSecret.id(), carol.id())).isFalse();

        UserBackupDocument legacyMissingRoleDoc = new UserBackupDocument(
                UserBackupDocument.SUPPORTED_SCHEMA_VERSION,
                T0,
                "alice",
                null,
                backupDoc.preferences(),
                List.of(),
                List.of(),
                List.of(),
                backupDoc.watchlists(),
                List.of(),
                List.of(),
                List.of("bob"),
                List.of(
                        new UserBackupDocument.DirectWatchlistShareEntry("Secret Gems", "bob", null),
                        new UserBackupDocument.DirectWatchlistShareEntry("Secret Gems", "bob", "INVALID_ROLE")
                )
        );
        importUseCase.execute(restoredAlice.id(), legacyMissingRoleDoc, false);
        assertThat(directShareRepo.findRole(restoredSecret.id(), bob.id())).contains(WatchlistShareRole.EDITOR);

        importUseCase.execute(restoredAlice.id(), legacyMissingRoleDoc, true);
        assertThat(directShareRepo.findRole(restoredSecret.id(), bob.id())).contains(WatchlistShareRole.VIEWER);
    }

    @Test
    void f26WatchlistRoomCommentsSuggestionsVotesAndRoomsEnabledRoundTripSafely() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistRoomRepository roomRepo = new InMemoryWatchlistRoomRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).releaseYear(new ReleaseYear(1999))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        MediaItem dune = MediaItem.builder(MediaId.random(), "Dune", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1160419")).tmdbId(438631L).releaseYear(new ReleaseYear(2021))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        MediaItem arrival = MediaItem.builder(MediaId.random(), "Arrival", MediaType.MOVIE)
                .imdbId(new ImdbId("tt2543164")).tmdbId(329865L).releaseYear(new ReleaseYear(2016))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrix, dune, arrival));

        User alice = User.register("alice_rooms", "hash", T0);
        User curator = User.register("curator_rooms", "hash", T0);
        User voter = User.register("bob_rooms", "hash", T0);
        userRepo.save(alice);
        userRepo.save(curator);
        userRepo.save(voter);

        Watchlist publicList = Watchlist.create(curator.id(), "Public Sci-Fi", List.of(matrix.id()), T0);
        publicList.changeVisibility(WatchlistVisibility.PUBLIC, "PUBSCIFI", T0);
        watchlistRepo.save(publicList);

        Watchlist privateCuratorList = Watchlist.create(curator.id(), "Curator Private", List.of(matrix.id()), T0);
        watchlistRepo.save(privateCuratorList);

        Watchlist aliceClosedOwned = Watchlist.create(alice.id(), "Locked Personal", List.of(matrix.id()), T0);
        aliceClosedOwned.setRoomsEnabled(false, T0);
        watchlistRepo.save(aliceClosedOwned);

        Watchlist aliceOpenOwned = Watchlist.create(alice.id(), "Open Personal", List.of(matrix.id()), T0);
        watchlistRepo.save(aliceOpenOwned);

        WatchlistComment publicComment = WatchlistComment.create(
                publicList.id(), alice.id(), new RoomCommentBody("Great sci-fi selection!"), T0);
        roomRepo.saveComment(publicComment);

        WatchlistComment ownedComment = WatchlistComment.create(
                aliceOpenOwned.id(), alice.id(), new RoomCommentBody("My list note"), T0);
        roomRepo.saveComment(ownedComment);

        WatchlistSuggestion aliceSuggestion = WatchlistSuggestion.propose(
                publicList.id(), dune.id(), alice.id(), SuggestionNote.ofNullable("Must watch"), T0);
        roomRepo.saveSuggestion(aliceSuggestion);
        roomRepo.ensureVoteAndUpdateCount(aliceSuggestion.id(), alice.id(), T0);

        WatchlistSuggestion otherSuggestion = WatchlistSuggestion.propose(
                publicList.id(), arrival.id(), voter.id(), SuggestionNote.ofNullable("Thoughtful sci-fi"), T0);
        roomRepo.saveSuggestion(otherSuggestion);
        roomRepo.ensureVoteAndUpdateCount(otherSuggestion.id(), voter.id(), T0);
        roomRepo.ensureVoteAndUpdateCount(otherSuggestion.id(), alice.id(), T0);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, FIXED_CLOCK
        );
        UserExportData exported = exportUseCase.execute(alice.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument backupDoc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        assertThat(backupDoc.roomComments()).hasSize(2);
        assertThat(backupDoc.roomSuggestions()).hasSize(1);
        assertThat(backupDoc.roomSuggestionVotes()).hasSize(2);
        assertThat(backupDoc.watchlists())
                .anySatisfy(wl -> {
                    assertThat(wl.name()).isEqualTo("Locked Personal");
                    assertThat(wl.effectiveRoomsEnabled()).isFalse();
                });

        roomRepo.deleteAllByUserAndAdjustVoteCounts(alice.id());
        watchlistRepo.deleteById(aliceClosedOwned.id());
        watchlistRepo.deleteById(aliceOpenOwned.id());

        User rebuilt = User.register("alice_rebuilt_rooms", "hash", T0.plusSeconds(60));
        userRepo.save(rebuilt);

        UserBackupDocument withForgedPrivateEntry = new UserBackupDocument(
                backupDoc.schemaVersion(),
                backupDoc.exportedAt(),
                backupDoc.username(),
                backupDoc.friendCode(),
                backupDoc.preferences(),
                backupDoc.watchProgress(),
                backupDoc.ratings(),
                backupDoc.reviews(),
                backupDoc.watchlists(),
                backupDoc.subscribedWatchlists(),
                backupDoc.tagVotes(),
                backupDoc.friends(),
                backupDoc.directWatchlistShares(),
                List.of(
                        backupDoc.roomComments().get(0),
                        backupDoc.roomComments().get(1),
                        new UserBackupDocument.RoomCommentEntry(
                                privateCuratorList.id().value(),
                                "Curator Private",
                                "curator_rooms",
                                "Unauthorized probe",
                                T0,
                                T0
                        )
                ),
                backupDoc.roomSuggestions(),
                backupDoc.roomSuggestionVotes()
        );

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, mediaRepo, null, tx, FIXED_CLOCK
        );
        AccountImportReport report = importUseCase.execute(rebuilt.id(), withForgedPrivateEntry, false);

        assertThat(report.roomCommentsAdded()).isEqualTo(2);
        assertThat(report.roomSuggestionsAdded()).isEqualTo(1);
        assertThat(report.roomVotesAdded()).isEqualTo(1);
        assertThat(report.roomItemsSkipped()).isGreaterThanOrEqualTo(2);

        Watchlist restoredLocked = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Locked Personal").orElseThrow();
        assertThat(restoredLocked.roomsEnabled()).isFalse();
        Watchlist restoredOpen = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Open Personal").orElseThrow();
        assertThat(restoredOpen.roomsEnabled()).isTrue();
        assertThat(roomRepo.countCommentsByWatchlist(restoredOpen.id())).isEqualTo(1);
        assertThat(roomRepo.countCommentsByWatchlist(privateCuratorList.id())).isEqualTo(0);
        assertThat(roomRepo.findSuggestionById(otherSuggestion.id()).orElseThrow().voteCount()).isEqualTo(2);
        assertThat(roomRepo.countSuggestionsByWatchlist(publicList.id(), SuggestionStatus.PENDING)).isEqualTo(2);

        AccountImportReport secondImport = importUseCase.execute(rebuilt.id(), withForgedPrivateEntry, false);
        assertThat(secondImport.roomCommentsAdded()).isEqualTo(0);
        assertThat(secondImport.roomSuggestionsAdded()).isEqualTo(0);
        assertThat(secondImport.roomVotesAdded()).isEqualTo(0);
    }

    @Test
    void f25CommunityTagVotesPreserveCustomLabelsDownvotesAndOverwriteConflicts() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).releaseYear(new ReleaseYear(1999))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrix));

        User alice = User.register("alice_tags", "hash", T0);
        User bob = User.register("bob_tags", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);

        tagVoteRepo.upsertVote(alice.id(), matrix.id(), TagSlug.of("sci-fi-noir"), "Sci-Fi Noir", (short) 1);
        tagVoteRepo.upsertVote(alice.id(), matrix.id(), TagSlug.of("noisy-keyword"), "noisy keyword", (short) -1);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo, FIXED_CLOCK);
        UserExportData exported = exportUseCase.execute(alice.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument doc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        assertThat(doc.tagVotes()).hasSize(2);
        assertThat(doc.tagVotes())
                .anySatisfy(entry -> {
                    assertThat(entry.tagSlug()).isEqualTo("sci-fi-noir");
                    assertThat(entry.tagLabel()).isEqualTo("Sci-Fi Noir");
                    assertThat(entry.vote()).isEqualTo((short) 1);
                })
                .anySatisfy(entry -> {
                    assertThat(entry.tagSlug()).isEqualTo("noisy-keyword");
                    assertThat(entry.vote()).isEqualTo((short) -1);
                });

        tagVoteRepo.upsertVote(bob.id(), matrix.id(), TagSlug.of("sci-fi-noir"), "Sci-Fi Noir", (short) -1);

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                mediaRepo, null, tx, FIXED_CLOCK);

        AccountImportReport mergeReport = importUseCase.execute(bob.id(), doc, false);
        assertThat(mergeReport.tagVotesToApply()).isEqualTo(1);
        assertThat(tagVoteRepo.findByUser(bob.id()))
                .filteredOn(v -> v.tagSlug().equals(TagSlug.of("sci-fi-noir")))
                .singleElement()
                .extracting(UserTagVote::vote)
                .isEqualTo((short) -1);

        AccountImportReport overwriteReport = importUseCase.execute(bob.id(), doc, true);
        assertThat(overwriteReport.tagVotesToApply()).isEqualTo(1);
        assertThat(tagVoteRepo.findByUser(bob.id()))
                .filteredOn(v -> v.tagSlug().equals(TagSlug.of("sci-fi-noir")))
                .singleElement()
                .satisfies(v -> {
                    assertThat(v.vote()).isEqualTo((short) 1);
                    assertThat(v.tagLabel()).isEqualTo("Sci-Fi Noir");
                });
    }

    @Test
    void f42LiveLinkedWatchlistsRoundTripPreservesSourcesAndFailsClosedOnInaccessibleTargets() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistRoomRepository roomRepo = new InMemoryWatchlistRoomRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem matrix = MediaItem.builder(MediaId.random(), "The Matrix", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0133093")).tmdbId(603L).releaseYear(new ReleaseYear(1999))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        MediaItem dune = MediaItem.builder(MediaId.random(), "Dune", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1160419")).tmdbId(438631L).releaseYear(new ReleaseYear(2021))
                .genres(Set.of(Genre.SCI_FI)).source(MetadataSource.TMDB).build();
        mediaRepo.upsertAuthoritative(List.of(matrix, dune));

        User alice = User.register("alice_f42", "hash", T0);
        User curator = User.register("curator_f42", "hash", T0);
        User rebuilt = User.register("rebuilt_f42", "hash", T0);
        userRepo.save(alice);
        userRepo.save(curator);
        userRepo.save(rebuilt);

        Watchlist aliceStatic = Watchlist.create(alice.id(), "Alice Core", List.of(matrix.id()), T0);
        Watchlist curatorPublic = Watchlist.create(curator.id(), "Curator Public", List.of(dune.id()), T0);
        curatorPublic.changeVisibility(WatchlistVisibility.PUBLIC, "CURPUB1", T0);
        Watchlist curatorPrivate = Watchlist.create(curator.id(), "Curator Secret", List.of(matrix.id()), T0);
        watchlistRepo.save(aliceStatic);
        watchlistRepo.save(curatorPublic);
        watchlistRepo.save(curatorPrivate);

        LiveWatchlistDefinition unionDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.UNION,
                List.of(
                        new LiveWatchlistSource.Persisted(aliceStatic.id()),
                        new LiveWatchlistSource.Persisted(curatorPublic.id())
                ));
        Watchlist liveUnion = Watchlist.createLiveLinked(
                alice.id(), "Live Union", unionDef, WatchlistVisibility.PUBLIC, T0);
        LiveWatchlistDefinition virtualDef = new LiveWatchlistDefinition(
                LiveWatchlistOperator.DIFFERENCE,
                List.of(
                        new LiveWatchlistSource.Persisted(aliceStatic.id()),
                        new LiveWatchlistSource.Virtual(VirtualWatchlistKind.SEEN)
                ));
        Watchlist liveVirtual = Watchlist.createLiveLinked(
                alice.id(), "Live Unseen", virtualDef, WatchlistVisibility.PRIVATE, T0);
        watchlistRepo.save(liveUnion);
        watchlistRepo.save(liveVirtual);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, FIXED_CLOCK);
        UserExportData exported = exportUseCase.execute(alice.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument doc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        UserBackupDocument.WatchlistEntry forgedExternalLive = new UserBackupDocument.WatchlistEntry(
                "Forged External Live",
                "PUBLIC",
                false,
                List.of(),
                List.of(),
                List.of(),
                Boolean.TRUE,
                "UNION",
                List.of(
                        new UserBackupDocument.LiveSourceEntry("OWNED", null, "Alice Core", null, null),
                        new UserBackupDocument.LiveSourceEntry("EXTERNAL", curatorPrivate.id().value(), null, null, null)
                )
        );
        List<UserBackupDocument.WatchlistEntry> allEntries = new java.util.ArrayList<>(doc.watchlists());
        allEntries.add(forgedExternalLive);
        UserBackupDocument augmented = new UserBackupDocument(
                doc.schemaVersion(),
                doc.exportedAt(),
                doc.username(),
                doc.friendCode(),
                doc.preferences(),
                doc.watchProgress(),
                doc.ratings(),
                doc.reviews(),
                allEntries,
                doc.subscribedWatchlists(),
                doc.tagVotes(),
                doc.friends(),
                doc.directWatchlistShares(),
                doc.roomComments(),
                doc.roomSuggestions(),
                doc.roomSuggestionVotes()
        );

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, mediaRepo, null, tx, FIXED_CLOCK);
        AccountImportReport report = importUseCase.execute(rebuilt.id(), augmented, false);
        assertThat(report.watchlistsToCreate()).isEqualTo(4);

        Watchlist restoredCore = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Alice Core").orElseThrow();
        Watchlist restoredUnion = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Live Union").orElseThrow();
        assertThat(restoredUnion.isLiveLinked()).isTrue();
        assertThat(restoredUnion.liveDefinition().operator()).isEqualTo(LiveWatchlistOperator.UNION);
        assertThat(restoredUnion.liveDefinition().sources()).containsExactly(
                new LiveWatchlistSource.Persisted(restoredCore.id()),
                new LiveWatchlistSource.Persisted(curatorPublic.id())
        );

        Watchlist restoredVirtual = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Live Unseen").orElseThrow();
        assertThat(restoredVirtual.isLiveLinked()).isTrue();
        assertThat(restoredVirtual.visibility()).isEqualTo(WatchlistVisibility.PRIVATE);
        assertThat(restoredVirtual.liveDefinition().sources()).containsExactly(
                new LiveWatchlistSource.Persisted(restoredCore.id()),
                new LiveWatchlistSource.Virtual(VirtualWatchlistKind.SEEN)
        );

        Watchlist restoredForged = watchlistRepo.findByOwnerAndName(rebuilt.id(), "Forged External Live").orElseThrow();
        assertThat(restoredForged.isLiveLinked()).isTrue();
        assertThat(restoredForged.liveDefinition().sources()).containsExactly(
                new LiveWatchlistSource.Persisted(restoredCore.id()),
                new LiveWatchlistSource.Missing()
        );
    }

    @Test
    void f43LikedWatchlistsRoundTripReappliesPublicLikesAndFailsClosedOnPrivateOrDeleted() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        InMemoryUserTagVoteRepository tagVoteRepo = new InMemoryUserTagVoteRepository();
        InMemoryFriendshipRepository friendshipRepo = new InMemoryFriendshipRepository();
        InMemoryWatchlistDirectShareRepository directShareRepo = new InMemoryWatchlistDirectShareRepository();
        InMemoryWatchlistRoomRepository roomRepo = new InMemoryWatchlistRoomRepository();
        InMemoryWatchlistLikeRepository likeRepo = new InMemoryWatchlistLikeRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        User alice = User.register("alice_f43", "hash", T0);
        User curator = User.register("curator_f43", "hash", T0);
        User rebuilt = User.register("rebuilt_f43", "hash", T0);
        userRepo.save(alice);
        userRepo.save(curator);
        userRepo.save(rebuilt);

        Watchlist publicCommunity = Watchlist.create(curator.id(), "Community Gems", List.of(), T0);
        publicCommunity.changeVisibility(WatchlistVisibility.PUBLIC, "PUBGEM1", T0);
        Watchlist officialList = Watchlist.createOfficial(curator.id(), "Official Top", List.of(), T0);
        Watchlist laterPrivate = Watchlist.create(curator.id(), "Turned Private", List.of(), T0);
        laterPrivate.changeVisibility(WatchlistVisibility.PUBLIC, "PRIVL8R", T0);
        watchlistRepo.save(publicCommunity);
        watchlistRepo.save(officialList);
        watchlistRepo.save(laterPrivate);

        likeRepo.toggleLike(alice.id(), publicCommunity.id(), T0);
        likeRepo.toggleLike(alice.id(), officialList.id(), T0);
        likeRepo.toggleLike(alice.id(), laterPrivate.id(), T0);

        ExportUserDataUseCase exportUseCase = new ExportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, likeRepo, FIXED_CLOCK);
        UserExportData exported = exportUseCase.execute(alice.id());
        String json = MAPPER.writeValueAsString(UserDtos.UserExportResponse.from(exported));
        UserBackupDocument doc = MAPPER.readValue(json, UserDtos.UserBackupImportPayload.class).toDocument();

        assertThat(doc.likedWatchlists()).hasSize(3);

        laterPrivate.changeVisibility(WatchlistVisibility.PRIVATE, null, T0.plusSeconds(30));
        watchlistRepo.save(laterPrivate);

        ImportUserDataUseCase importUseCase = new ImportUserDataUseCase(
                userRepo, watchlistRepo, subRepo, pinRepo, tagRepo, reviewRepo, tagVoteRepo,
                friendshipRepo, directShareRepo, roomRepo, likeRepo, mediaRepo, null, tx, FIXED_CLOCK);

        AccountImportReport firstReport = importUseCase.execute(rebuilt.id(), doc, false);
        assertThat(firstReport.likedWatchlistsAdded()).isEqualTo(2);
        assertThat(likeRepo.findLikedWatchlistIds(
                rebuilt.id(),
                List.of(publicCommunity.id(), officialList.id(), laterPrivate.id())
        )).containsExactlyInAnyOrder(publicCommunity.id(), officialList.id());

        AccountImportReport secondReport = importUseCase.execute(rebuilt.id(), doc, false);
        assertThat(secondReport.likedWatchlistsAdded()).isEqualTo(0);
    }
}
