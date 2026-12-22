package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.TitleRefResolutionResult;
import com.imdbselector.application.usecase.user.BackupPersonalActivityPlanner.ProgressPlan;
import com.imdbselector.application.usecase.user.BackupPersonalActivityPlanner.RatingPlan;
import com.imdbselector.application.usecase.user.BackupPersonalActivityPlanner.RatingWrite;
import com.imdbselector.application.usecase.user.BackupPersonalActivityPlanner.ReviewPlan;
import com.imdbselector.application.usecase.user.BackupPersonalActivityPlanner.TagVotePlan;
import com.imdbselector.application.usecase.user.BackupPreferencesPlanner.PreferencePlan;
import com.imdbselector.application.usecase.user.BackupPreferencesPlanner.SubscribedTarget;
import com.imdbselector.application.usecase.user.BackupPreferencesPlanner.SubscriptionPlan;
import com.imdbselector.application.usecase.user.BackupRoomPlanner.RoomPlan;
import com.imdbselector.application.usecase.user.BackupSocialPlanner.SocialPlan;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistAction;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistImportPlan;
import com.imdbselector.application.usecase.user.UserBackupDocument.LikedWatchlistEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.ProgressEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RatingEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.ReviewEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RoomSuggestionEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RoomSuggestionVoteEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagVoteEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.WatchlistEntry;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class ImportUserDataUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final ReviewRepository reviewRepository;
    private final UserTagVoteRepository tagVoteRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final WatchlistLikeRepository likeRepository;
    private final MediaItemRepository mediaItemRepository;
    private final MediaCatalogLookupPort catalogLookup;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ImportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            ReviewRepository reviewRepository,
            UserTagVoteRepository tagVoteRepository,
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(
                userRepository,
                watchlistRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                reviewRepository,
                tagVoteRepository,
                null,
                null,
                null,
                mediaItemRepository,
                catalogLookup,
                transactionPort,
                clock
        );
    }

    public ImportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            ReviewRepository reviewRepository,
            UserTagVoteRepository tagVoteRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(
                userRepository,
                watchlistRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                reviewRepository,
                tagVoteRepository,
                friendshipRepository,
                directShareRepository,
                null,
                mediaItemRepository,
                catalogLookup,
                transactionPort,
                clock
        );
    }

    public ImportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            ReviewRepository reviewRepository,
            UserTagVoteRepository tagVoteRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(
                userRepository,
                watchlistRepository,
                subscriptionRepository,
                pinRepository,
                tagRepository,
                reviewRepository,
                tagVoteRepository,
                friendshipRepository,
                directShareRepository,
                roomRepository,
                null,
                mediaItemRepository,
                catalogLookup,
                transactionPort,
                clock
        );
    }

    public ImportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            ReviewRepository reviewRepository,
            UserTagVoteRepository tagVoteRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            WatchlistLikeRepository likeRepository,
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.pinRepository = pinRepository;
        this.tagRepository = tagRepository;
        this.reviewRepository = reviewRepository;
        this.tagVoteRepository = tagVoteRepository;
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = roomRepository;
        this.likeRepository = likeRepository;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.catalogLookup = catalogLookup;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public AccountImportReport preview(UserId actorId, UserBackupDocument document, boolean overwriteConflicts) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(document, "document must not be null");
        document.validateBounds();

        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        List<TitleRef> allRefs = collectTitleRefs(document);
        TitleRefResolutionResult resolution = CatalogMediaResolution.resolveByTitleRefsReadOnly(
                mediaItemRepository, allRefs);

        RestorePlan plan = buildPlan(actor, document, resolution, overwriteConflicts, true);
        return plan.report();
    }

    public AccountImportReport execute(UserId actorId, UserBackupDocument document, boolean overwriteConflicts) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(document, "document must not be null");
        document.validateBounds();

        userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        List<TitleRef> allRefs = collectTitleRefs(document);
        TitleRefResolutionResult resolution = CatalogMediaResolution.resolveByTitleRefs(
                mediaItemRepository,
                catalogLookup,
                allRefs,
                CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
        );

        return transactionPort.inTransaction(() -> {
            User actor = userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
            RestorePlan plan = buildPlan(actor, document, resolution, overwriteConflicts, false);
            applyPlan(actor, plan);
            return plan.report();
        });
    }

    private RestorePlan buildPlan(
            User actor,
            UserBackupDocument document,
            TitleRefResolutionResult resolution,
            boolean overwriteConflicts,
            boolean dryRun
    ) {
        UserId actorId = actor.id();
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        Map<String, MediaItem> resolvedByKey = resolution.resolvedByKey();

        PreferencePlan prefPlan = BackupPreferencesPlanner.planPreferences(actor, document.preferences(), overwriteConflicts);
        ProgressPlan progressPlan = BackupPersonalActivityPlanner.planWatchProgress(
                actor, document.watchProgress(), resolvedByKey, overwriteConflicts);
        RatingPlan ratingPlan = BackupPersonalActivityPlanner.planRatings(
                actorId, document.ratings(), resolvedByKey, reviewRepository, overwriteConflicts, now);
        ReviewPlan reviewPlan = BackupPersonalActivityPlanner.planReviews(
                actorId, document.reviews(), resolvedByKey, reviewRepository, now, today);
        WatchlistImportPlan watchlistPlan = BackupWatchlistPlanner.planWatchlists(
                actorId, document.watchlists(), resolvedByKey, watchlistRepository, tagRepository, overwriteConflicts);
        SubscriptionPlan subPlan = BackupPreferencesPlanner.planSubscriptions(
                actorId, document.subscribedWatchlists(), subscriptionRepository, watchlistRepository);
        TagVotePlan tagVotePlan = BackupPersonalActivityPlanner.planTagVotes(
                actorId, document.tagVotes(), resolvedByKey, tagVoteRepository, overwriteConflicts);
        SocialPlan socialPlan = BackupSocialPlanner.planSocial(
                actor,
                document,
                watchlistPlan,
                userRepository,
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                overwriteConflicts
        );
        RoomPlan roomPlan = BackupRoomPlanner.planRooms(
                actor,
                document,
                resolvedByKey,
                watchlistPlan,
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                roomRepository,
                now
        );

        Set<WatchlistId> alreadyPinned = pinRepository == null
                ? Set.of()
                : pinRepository.findPinnedWatchlistIds(actorId);
        int currentPins = alreadyPinned.size();
        int pinsToAdd = 0;
        int pinsSkippedDueToLimit = 0;
        List<WatchlistId> existingWatchlistsToPin = new ArrayList<>();

        for (WatchlistAction action : watchlistPlan.actions()) {
            if (!action.pinRequested()) {
                continue;
            }
            WatchlistId existingId = action.existingWatchlist() == null ? null : action.existingWatchlist().id();
            if (existingId != null && alreadyPinned.contains(existingId)) {
                continue;
            }
            if (currentPins < PinWatchlistUseCase.MAX_PINS_PER_USER) {
                currentPins++;
                pinsToAdd++;
                action.grantPin();
            } else {
                pinsSkippedDueToLimit++;
            }
        }
        for (SubscribedTarget target : subPlan.targets()) {
            if (!target.pinRequested()) {
                continue;
            }
            if (alreadyPinned.contains(target.watchlistId())) {
                continue;
            }
            if (currentPins < PinWatchlistUseCase.MAX_PINS_PER_USER) {
                currentPins++;
                pinsToAdd++;
                existingWatchlistsToPin.add(target.watchlistId());
            } else {
                pinsSkippedDueToLimit++;
            }
        }

        List<LikedWatchlistTarget> likedWatchlistsToAdd = planLikedWatchlists(actorId, document.likedWatchlists(), now);

        AccountImportReport report = new AccountImportReport(
                dryRun,
                overwriteConflicts,
                prefPlan.preferencesChanged(),
                prefPlan.addedStreamingCount(),
                watchlistPlan.toCreateCount(),
                watchlistPlan.toMergeCount(),
                watchlistPlan.toOverwriteCount(),
                progressPlan.toAddCount(),
                progressPlan.toUpdateCount(),
                ratingPlan.toAddCount(),
                ratingPlan.toUpdateCount(),
                reviewPlan.reviewsToInsert().size(),
                reviewPlan.duplicateCount(),
                subPlan.toSubscribeIds().size(),
                pinsToAdd,
                pinsSkippedDueToLimit,
                tagVotePlan.votesToUpsert().size(),
                socialPlan.toAccept().size(),
                socialPlan.toRequest().size(),
                socialPlan.friendsSkipped(),
                socialPlan.directSharesToAdd().size(),
                socialPlan.directSharesSkipped(),
                roomPlan.commentsToAdd().size(),
                roomPlan.suggestionsToAdd().size(),
                roomPlan.votesToAdd().size(),
                roomPlan.skippedCount(),
                likedWatchlistsToAdd.size(),
                resolution.unresolvedTitles()
        );

        return new RestorePlan(
                report,
                prefPlan,
                progressPlan,
                ratingPlan,
                reviewPlan,
                watchlistPlan,
                subPlan,
                existingWatchlistsToPin,
                tagVotePlan,
                socialPlan,
                roomPlan,
                likedWatchlistsToAdd
        );
    }

    private List<LikedWatchlistTarget> planLikedWatchlists(
            UserId actorId,
            List<LikedWatchlistEntry> entries,
            Instant now
    ) {
        if (likeRepository == null || entries == null || entries.isEmpty()) {
            return List.of();
        }
        Map<WatchlistId, Instant> requestedById = new LinkedHashMap<>();
        for (LikedWatchlistEntry entry : entries) {
            if (entry == null || entry.watchlistId() == null) {
                continue;
            }
            WatchlistId id = new WatchlistId(entry.watchlistId());
            requestedById.putIfAbsent(id, entry.likedAt() == null ? now : entry.likedAt());
        }
        if (requestedById.isEmpty()) {
            return List.of();
        }
        Map<WatchlistId, Watchlist> existingById = watchlistRepository.findByIds(requestedById.keySet()).stream()
                .filter(w -> !w.isDeleted() && w.visibility() == WatchlistVisibility.PUBLIC)
                .collect(Collectors.toMap(Watchlist::id, w -> w, (a, b) -> a));
        if (existingById.isEmpty()) {
            return List.of();
        }
        Set<WatchlistId> alreadyLiked = likeRepository.findLikedWatchlistIds(actorId, existingById.keySet());
        List<LikedWatchlistTarget> toAdd = new ArrayList<>();
        for (Map.Entry<WatchlistId, Instant> entry : requestedById.entrySet()) {
            WatchlistId id = entry.getKey();
            if (existingById.containsKey(id) && !alreadyLiked.contains(id)) {
                toAdd.add(new LikedWatchlistTarget(id, entry.getValue()));
            }
        }
        return List.copyOf(toAdd);
    }

    private void applyPlan(User actor, RestorePlan plan) {
        UserId actorId = actor.id();
        Instant now = clock.instant();

        PreferencePlan prefPlan = plan.preferencePlan();
        boolean userChanged = false;
        if (prefPlan.nextQueryFlavor() != null && prefPlan.nextQueryFlavor() != actor.queryFlavor()) {
            actor.changeQueryFlavor(prefPlan.nextQueryFlavor());
            userChanged = true;
        }
        if (prefPlan.updateWatchRegion() && !Objects.equals(prefPlan.nextWatchRegion(), actor.watchRegion())) {
            actor.changeWatchRegion(prefPlan.nextWatchRegion());
            userChanged = true;
        }
        if (prefPlan.replaceSubscriptions()) {
            actor.replaceSubscriptions(prefPlan.nextSubscriptions());
            userChanged = true;
        }

        for (MediaItem seenItem : plan.progressPlan().toMarkSeen()) {
            actor.markAsSeen(seenItem.id());
            userChanged = true;
        }
        for (MediaItem progressItem : plan.progressPlan().toMarkInProgress()) {
            if (actor.hasSeen(progressItem.id())) {
                actor.unmarkAsSeen(progressItem.id());
            }
            actor.startProgress(progressItem);
            userChanged = true;
        }
        if (userChanged) {
            userRepository.save(actor);
        }

        if (reviewRepository != null) {
            for (RatingWrite write : plan.ratingPlan().writes()) {
                reviewRepository.upsertUserRatingAndAdjustAggregate(
                        actorId, write.mediaId(), write.rating(), write.updatedAt());
            }
            for (Review review : plan.reviewPlan().reviewsToInsert()) {
                reviewRepository.saveReview(review);
            }
        }

        BackupWatchlistPlanner.applyWatchlistsAndPins(
                actorId,
                plan.watchlistPlan(),
                watchlistRepository,
                tagRepository,
                pinRepository,
                friendshipRepository,
                directShareRepository,
                now
        );

        for (WatchlistId targetId : plan.subscriptionPlan().toSubscribeIds()) {
            subscriptionRepository.subscribe(actorId, targetId);
        }
        if (pinRepository != null) {
            for (WatchlistId pinId : plan.existingWatchlistsToPin()) {
                pinRepository.pin(new WatchlistPin(actorId, pinId, now));
            }
        }

        if (tagVoteRepository != null) {
            for (UserTagVote vote : plan.tagVotePlan().votesToUpsert()) {
                tagVoteRepository.upsertVote(actorId, vote.mediaId(), vote.tagSlug(), vote.tagLabel(), vote.vote());
            }
        }

        BackupSocialPlanner.applySocialPlan(
                actor,
                plan.socialPlan(),
                userRepository,
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                now
        );

        BackupRoomPlanner.applyRoomPlan(
                actor,
                plan.roomPlan(),
                watchlistRepository,
                roomRepository,
                now
        );

        if (likeRepository != null && !plan.likedWatchlistsToAdd().isEmpty()) {
            for (LikedWatchlistTarget target : plan.likedWatchlistsToAdd()) {
                likeRepository.addLikeIdempotent(actorId, target.watchlistId(), target.likedAt());
            }
        }
    }

    private static List<TitleRef> collectTitleRefs(UserBackupDocument document) {
        List<TitleRef> refs = new ArrayList<>();
        for (ProgressEntry entry : document.watchProgress()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        for (RatingEntry entry : document.ratings()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        for (ReviewEntry entry : document.reviews()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        for (WatchlistEntry entry : document.watchlists()) {
            if (entry != null && entry.items() != null) {
                for (TitleRef item : entry.items()) {
                    if (item != null) {
                        refs.add(item);
                    }
                }
            }
        }
        for (TagVoteEntry entry : document.tagVotes()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        for (RoomSuggestionEntry entry : document.roomSuggestions()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        for (RoomSuggestionVoteEntry entry : document.roomSuggestionVotes()) {
            if (entry != null && entry.media() != null) {
                refs.add(entry.media());
            }
        }
        return refs;
    }

    private record LikedWatchlistTarget(WatchlistId watchlistId, Instant likedAt) {
    }

    private record RestorePlan(
            AccountImportReport report,
            PreferencePlan preferencePlan,
            ProgressPlan progressPlan,
            RatingPlan ratingPlan,
            ReviewPlan reviewPlan,
            WatchlistImportPlan watchlistPlan,
            SubscriptionPlan subscriptionPlan,
            List<WatchlistId> existingWatchlistsToPin,
            TagVotePlan tagVotePlan,
            SocialPlan socialPlan,
            RoomPlan roomPlan,
            List<LikedWatchlistTarget> likedWatchlistsToAdd
    ) {
    }
}
