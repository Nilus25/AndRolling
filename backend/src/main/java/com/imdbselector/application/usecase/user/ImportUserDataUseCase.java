package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.TitleRefResolutionResult;
import com.imdbselector.application.usecase.user.UserBackupDocument.Preferences;
import com.imdbselector.application.usecase.user.UserBackupDocument.ProgressEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RatingEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.ReviewEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.SubscribedWatchlistEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.SubscriptionItem;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagLinkEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagVoteEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.WatchlistEntry;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.UserTagVote;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistTagHierarchy;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class ImportUserDataUseCase {
    private static final int REVIEW_PAGE_SIZE = 500;
    private static final int MAX_EXISTING_REVIEWS_SCAN = 20_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SHARE_CODE_BYTES = 12;

    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final ReviewRepository reviewRepository;
    private final UserTagVoteRepository tagVoteRepository;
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
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.pinRepository = pinRepository;
        this.tagRepository = tagRepository;
        this.reviewRepository = reviewRepository;
        this.tagVoteRepository = tagVoteRepository;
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

        PreferencePlan prefPlan = planPreferences(actor, document.preferences(), overwriteConflicts);
        ProgressPlan progressPlan = planWatchProgress(actor, document.watchProgress(), resolvedByKey, overwriteConflicts);
        RatingPlan ratingPlan = planRatings(actorId, document.ratings(), resolvedByKey, overwriteConflicts, now);
        ReviewPlan reviewPlan = planReviews(actorId, document.reviews(), resolvedByKey, now, today);
        WatchlistImportPlan watchlistPlan = planWatchlists(actorId, document.watchlists(), resolvedByKey, overwriteConflicts);
        SubscriptionPlan subPlan = planSubscriptions(actorId, document.subscribedWatchlists());
        TagVotePlan tagVotePlan = planTagVotes(actorId, document.tagVotes(), resolvedByKey, overwriteConflicts);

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
                tagVotePlan
        );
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

        for (WatchlistAction action : plan.watchlistPlan().actions()) {
            Watchlist saved;
            if (action.kind() == WatchlistActionKind.CREATE) {
                String shareCode = action.targetVisibility() == WatchlistVisibility.PRIVATE
                        ? null
                        : generateUniqueShareCode();
                Watchlist created = new Watchlist(
                        WatchlistId.random(),
                        actorId,
                        action.name(),
                        action.targetVisibility(),
                        shareCode,
                        action.finalItems(),
                        now,
                        now,
                        false
                );
                saved = watchlistRepository.save(created);
            } else {
                Watchlist existing = action.existingWatchlist();
                existing.replaceItems(action.finalItems(), now);
                if (action.kind() == WatchlistActionKind.OVERWRITE) {
                    String nextShareCode = switch (action.targetVisibility()) {
                        case PRIVATE -> null;
                        case SHARED, PUBLIC -> existing.shareCode() != null
                                ? existing.shareCode()
                                : generateUniqueShareCode();
                    };
                    existing.changeVisibility(action.targetVisibility(), nextShareCode, now);
                }
                saved = watchlistRepository.save(existing);
            }

            if (tagRepository != null && action.tagHierarchy() != null) {
                for (TagSlug slug : action.tagHierarchy().tags()) {
                    tagRepository.ensureTagExists(slug, defaultLabelFromSlug(slug.value()));
                }
                tagRepository.replaceTags(saved.id(), action.tagHierarchy().tags(), action.tagHierarchy().links());
            }
            if (pinRepository != null && action.shouldPin()) {
                pinRepository.pin(new WatchlistPin(actorId, saved.id(), now));
            }
        }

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
                tagVoteRepository.upsertVote(actorId, vote.mediaId(), vote.tagSlug(), vote.vote());
            }
        }
    }

    private static PreferencePlan planPreferences(
            User actor,
            Preferences backupPrefs,
            boolean overwriteConflicts
    ) {
        if (backupPrefs == null) {
            return new PreferencePlan(null, null, false, Set.of(), false, false, 0);
        }

        QueryFlavor parsedFlavor = backupPrefs.queryFlavor() == null || backupPrefs.queryFlavor().isBlank()
                ? null
                : QueryFlavor.fromString(backupPrefs.queryFlavor());
        RegionCode parsedRegion = backupPrefs.watchRegion() == null || backupPrefs.watchRegion().isBlank()
                ? null
                : RegionCode.of(backupPrefs.watchRegion());

        Set<UserSubscription> backupSubs = new LinkedHashSet<>();
        for (SubscriptionItem item : backupPrefs.subscriptions()) {
            if (item == null || item.providerId() <= 0 || item.regionCode() == null || item.regionCode().isBlank()) {
                throw new IllegalArgumentException("Invalid streaming subscription in backup");
            }
            backupSubs.add(UserSubscription.of(item.providerId(), item.regionCode()));
        }

        QueryFlavor nextFlavor = null;
        if (parsedFlavor != null) {
            if (overwriteConflicts) {
                if (parsedFlavor != actor.queryFlavor()) {
                    nextFlavor = parsedFlavor;
                }
            } else if (actor.queryFlavor() == QueryFlavor.NETFLIX_AND_CHILL && parsedFlavor != QueryFlavor.NETFLIX_AND_CHILL) {
                nextFlavor = parsedFlavor;
            }
        }

        boolean updateRegion = false;
        RegionCode nextRegion = actor.watchRegion();
        if (overwriteConflicts) {
            if (!Objects.equals(parsedRegion, actor.watchRegion())) {
                updateRegion = true;
                nextRegion = parsedRegion;
            }
        } else if (actor.watchRegion() == null && parsedRegion != null) {
            updateRegion = true;
            nextRegion = parsedRegion;
        }

        Set<UserSubscription> nextSubs = new LinkedHashSet<>();
        boolean replaceSubs = false;
        int addedSubCount = 0;
        if (overwriteConflicts) {
            if (!backupSubs.equals(actor.subscriptions())) {
                replaceSubs = true;
                nextSubs.addAll(backupSubs);
                for (UserSubscription sub : backupSubs) {
                    if (!actor.subscriptions().contains(sub)) {
                        addedSubCount++;
                    }
                }
            }
        } else if (!backupSubs.isEmpty()) {
            nextSubs.addAll(actor.subscriptions());
            for (UserSubscription sub : backupSubs) {
                if (nextSubs.size() >= UserBackupDocument.MAX_STREAMING_SUBSCRIPTIONS) {
                    break;
                }
                if (nextSubs.add(sub)) {
                    addedSubCount++;
                    replaceSubs = true;
                }
            }
        }

        boolean prefsChanged = nextFlavor != null || updateRegion;
        return new PreferencePlan(nextFlavor, nextRegion, updateRegion, nextSubs, replaceSubs, prefsChanged, addedSubCount);
    }

    private static ProgressPlan planWatchProgress(
            User actor,
            List<ProgressEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            boolean overwriteConflicts
    ) {
        Map<MediaId, MediaItem> desiredItems = new LinkedHashMap<>();
        Map<MediaId, ProgressStatus> desiredStatus = new LinkedHashMap<>();

        for (ProgressEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.status() == null) {
                continue;
            }
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            desiredItems.putIfAbsent(item.id(), item);
            ProgressStatus existing = desiredStatus.get(item.id());
            if (existing == null || entry.status() == ProgressStatus.SEEN) {
                desiredStatus.put(item.id(), entry.status());
            }
        }

        List<MediaItem> toSeen = new ArrayList<>();
        List<MediaItem> toInProgress = new ArrayList<>();
        int toAdd = 0;
        int toUpdate = 0;

        for (Map.Entry<MediaId, ProgressStatus> entry : desiredStatus.entrySet()) {
            MediaId mediaId = entry.getKey();
            MediaItem item = desiredItems.get(mediaId);
            ProgressStatus target = entry.getValue();

            if (target == ProgressStatus.SEEN) {
                if (!actor.hasSeen(mediaId)) {
                    toSeen.add(item);
                    if (actor.isInProgress(mediaId)) {
                        toUpdate++;
                    } else {
                        toAdd++;
                    }
                }
            } else if (target == ProgressStatus.IN_PROGRESS && item.mediaType().isEpisodic()) {
                if (actor.hasSeen(mediaId)) {
                    if (overwriteConflicts) {
                        toInProgress.add(item);
                        toUpdate++;
                    }
                } else if (!actor.isInProgress(mediaId)) {
                    toInProgress.add(item);
                    toAdd++;
                }
            }
        }
        return new ProgressPlan(toSeen, toInProgress, toAdd, toUpdate);
    }

    private RatingPlan planRatings(
            UserId actorId,
            List<RatingEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            boolean overwriteConflicts,
            Instant now
    ) {
        if (reviewRepository == null || entries.isEmpty()) {
            return new RatingPlan(List.of(), 0, 0);
        }
        Map<MediaId, Rating> existing = reviewRepository.findUserRatingsByUser(actorId);
        Map<MediaId, RatingWrite> plannedByMedia = new LinkedHashMap<>();

        for (RatingEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.rating() == null) {
                continue;
            }
            Rating parsed = normalizeRating(entry.rating());
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            Instant updatedAt = entry.updatedAt() == null ? now : entry.updatedAt();
            plannedByMedia.put(item.id(), new RatingWrite(item.id(), parsed, updatedAt));
        }

        List<RatingWrite> writes = new ArrayList<>();
        int toAdd = 0;
        int toUpdate = 0;
        for (RatingWrite write : plannedByMedia.values()) {
            Rating current = existing.get(write.mediaId());
            if (current == null) {
                writes.add(write);
                toAdd++;
            } else if (overwriteConflicts && current.value().compareTo(write.rating().value()) != 0) {
                writes.add(write);
                toUpdate++;
            }
        }
        return new RatingPlan(writes, toAdd, toUpdate);
    }

    private ReviewPlan planReviews(
            UserId actorId,
            List<ReviewEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            Instant now,
            LocalDate today
    ) {
        if (reviewRepository == null || entries.isEmpty()) {
            return new ReviewPlan(List.of(), 0);
        }
        Set<ReviewDedupeKey> seenKeys = new HashSet<>();
        for (Review existing : fetchAllExistingReviews(actorId)) {
            seenKeys.add(ReviewDedupeKey.from(
                    existing.mediaId(),
                    existing.watchedAt(),
                    existing.rating(),
                    existing.reviewText() == null ? null : existing.reviewText().value()
            ));
        }

        List<Review> toInsert = new ArrayList<>();
        int duplicates = 0;
        for (ReviewEntry entry : entries) {
            if (entry == null || entry.media() == null) {
                continue;
            }
            Rating rating = entry.rating() == null ? null : normalizeRating(entry.rating());
            ReviewText text = ReviewText.ofNullable(entry.reviewText());
            if (rating == null && text == null) {
                continue;
            }
            if (entry.watchedAt() != null) {
                CreateReviewUseCase.validateWatchedAt(entry.watchedAt(), today);
            }
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            ReviewDedupeKey key = ReviewDedupeKey.from(
                    item.id(),
                    entry.watchedAt(),
                    rating,
                    text == null ? null : text.value()
            );
            if (!seenKeys.add(key)) {
                duplicates++;
                continue;
            }
            Instant createdAt = entry.createdAt() == null ? now : entry.createdAt();
            Instant updatedAt = entry.updatedAt() == null ? createdAt : entry.updatedAt();
            toInsert.add(new Review(
                    ReviewId.random(),
                    actorId,
                    item.id(),
                    rating,
                    text,
                    entry.watchedAt(),
                    createdAt,
                    updatedAt
            ));
        }
        return new ReviewPlan(toInsert, duplicates);
    }

    private WatchlistImportPlan planWatchlists(
            UserId actorId,
            List<WatchlistEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            boolean overwriteConflicts
    ) {
        Map<String, Watchlist> existingByLowerName = new LinkedHashMap<>();
        for (Watchlist existing : watchlistRepository.findByOwner(actorId)) {
            if (!existing.isDeleted()) {
                existingByLowerName.put(existing.name().trim().toLowerCase(Locale.ROOT), existing);
            }
        }
        List<WatchlistId> existingIds = existingByLowerName.values().stream().map(Watchlist::id).toList();
        Map<WatchlistId, List<Tag>> existingTagsMap = tagRepository == null || existingIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagsByWatchlistIds(existingIds);
        Map<WatchlistId, List<TagLink>> existingLinksMap = tagRepository == null || existingIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagLinksByWatchlistIds(existingIds);

        List<WatchlistAction> actions = new ArrayList<>();
        Set<String> seenNewNames = new HashSet<>();
        int toCreate = 0;
        int toMerge = 0;
        int toOverwrite = 0;

        for (WatchlistEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            String validatedName = WatchlistName.of(entry.name()).value();
            String lowerName = validatedName.toLowerCase(Locale.ROOT);
            WatchlistVisibility targetVisibility = parseVisibility(entry.visibility());

            List<MediaId> incomingItems = new ArrayList<>();
            Set<MediaId> seenIncoming = new LinkedHashSet<>();
            for (TitleRef itemRef : entry.items()) {
                MediaItem resolved = itemRef == null ? null : resolvedByKey.get(CatalogMediaResolution.keyFor(itemRef));
                if (resolved != null && seenIncoming.add(resolved.id())) {
                    incomingItems.add(resolved.id());
                }
            }

            List<TagSlug> incomingSlugs = new ArrayList<>();
            for (String rawSlug : entry.tags()) {
                if (rawSlug != null && !rawSlug.isBlank()) {
                    incomingSlugs.add(TagSlug.of(rawSlug));
                }
            }
            List<TagLink> incomingLinks = new ArrayList<>();
            for (TagLinkEntry linkEntry : entry.tagLinks()) {
                if (linkEntry != null && linkEntry.parentSlug() != null && linkEntry.childSlug() != null) {
                    incomingLinks.add(new TagLink(TagSlug.of(linkEntry.parentSlug()), TagSlug.of(linkEntry.childSlug())));
                }
            }

            Watchlist existing = existingByLowerName.get(lowerName);
            if (existing == null && seenNewNames.add(lowerName)) {
                WatchlistTagHierarchy hierarchy = buildSafeHierarchy(incomingSlugs, incomingLinks);
                actions.add(new WatchlistAction(
                        WatchlistActionKind.CREATE,
                        null,
                        validatedName,
                        targetVisibility,
                        incomingItems,
                        hierarchy,
                        entry.pinned()
                ));
                toCreate++;
            } else if (existing != null) {
                if (overwriteConflicts) {
                    WatchlistTagHierarchy hierarchy = buildSafeHierarchy(incomingSlugs, incomingLinks);
                    actions.add(new WatchlistAction(
                            WatchlistActionKind.OVERWRITE,
                            existing,
                            validatedName,
                            targetVisibility,
                            incomingItems,
                            hierarchy,
                            entry.pinned()
                    ));
                    toOverwrite++;
                } else {
                    Set<MediaId> mergedSet = new LinkedHashSet<>(existing.mediaItemIds());
                    mergedSet.addAll(incomingItems);
                    List<TagSlug> existingSlugs = existingTagsMap.getOrDefault(existing.id(), List.of()).stream()
                            .map(Tag::slug)
                            .toList();
                    List<TagLink> existingLinks = existingLinksMap.getOrDefault(existing.id(), List.of());

                    List<TagSlug> mergedSlugs = new ArrayList<>(existingSlugs);
                    mergedSlugs.addAll(incomingSlugs);
                    List<TagLink> mergedLinks = new ArrayList<>(existingLinks);
                    mergedLinks.addAll(incomingLinks);

                    WatchlistTagHierarchy hierarchy = buildSafeHierarchy(mergedSlugs, mergedLinks);
                    actions.add(new WatchlistAction(
                            WatchlistActionKind.MERGE,
                            existing,
                            existing.name(),
                            existing.visibility(),
                            List.copyOf(mergedSet),
                            hierarchy,
                            entry.pinned()
                    ));
                    toMerge++;
                }
            }
        }
        return new WatchlistImportPlan(actions, toCreate, toMerge, toOverwrite);
    }

    private SubscriptionPlan planSubscriptions(UserId actorId, List<SubscribedWatchlistEntry> entries) {
        if (entries.isEmpty()) {
            return new SubscriptionPlan(List.of(), List.of());
        }
        Set<WatchlistId> currentSubs = new LinkedHashSet<>(subscriptionRepository.findSubscribedWatchlistIds(actorId));
        List<WatchlistId> requestedIds = entries.stream()
                .filter(Objects::nonNull)
                .map(SubscribedWatchlistEntry::watchlistId)
                .filter(Objects::nonNull)
                .distinct()
                .map(WatchlistId::new)
                .toList();
        if (requestedIds.isEmpty()) {
            return new SubscriptionPlan(List.of(), List.of());
        }
        Map<WatchlistId, Watchlist> foundById = new LinkedHashMap<>();
        for (Watchlist watchlist : watchlistRepository.findByIds(requestedIds)) {
            foundById.put(watchlist.id(), watchlist);
        }

        List<WatchlistId> toSubscribe = new ArrayList<>();
        List<SubscribedTarget> targets = new ArrayList<>();
        Set<WatchlistId> seenTargets = new LinkedHashSet<>();

        for (SubscribedWatchlistEntry entry : entries) {
            if (entry == null || entry.watchlistId() == null) {
                continue;
            }
            WatchlistId targetId = new WatchlistId(entry.watchlistId());
            if (!seenTargets.add(targetId)) {
                continue;
            }
            Watchlist watchlist = foundById.get(targetId);
            if (watchlist == null || watchlist.isDeleted() || watchlist.isOwnedBy(actorId)) {
                continue;
            }
            boolean alreadySubscribed = currentSubs.contains(watchlist.id());
            boolean allowedPublic = watchlist.visibility() == WatchlistVisibility.PUBLIC;
            if (!alreadySubscribed && !allowedPublic) {
                continue;
            }
            if (!alreadySubscribed) {
                toSubscribe.add(watchlist.id());
            }
            targets.add(new SubscribedTarget(watchlist.id(), entry.pinned()));
        }
        return new SubscriptionPlan(toSubscribe, targets);
    }

    private TagVotePlan planTagVotes(
            UserId actorId,
            List<TagVoteEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            boolean overwriteConflicts
    ) {
        if (tagVoteRepository == null || entries.isEmpty()) {
            return new TagVotePlan(List.of());
        }
        Map<String, Short> existingByKey = new HashMap<>();
        for (UserTagVote existing : tagVoteRepository.findByUser(actorId)) {
            existingByKey.put(existing.mediaId().value() + ":" + existing.tagSlug().value(), existing.vote());
        }

        Map<String, UserTagVote> plannedByKey = new LinkedHashMap<>();
        for (TagVoteEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.tagSlug() == null || entry.tagSlug().isBlank()) {
                continue;
            }
            TagSlug slug = TagSlug.of(entry.tagSlug());
            if (entry.vote() != 1 && entry.vote() != -1) {
                throw new IllegalArgumentException("Invalid tagVote value: " + entry.vote());
            }
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            String key = item.id().value() + ":" + slug.value();
            plannedByKey.put(key, new UserTagVote(item.id(), slug, entry.vote()));
        }

        List<UserTagVote> toUpsert = new ArrayList<>();
        for (Map.Entry<String, UserTagVote> entry : plannedByKey.entrySet()) {
            Short current = existingByKey.get(entry.getKey());
            if (current == null) {
                toUpsert.add(entry.getValue());
            } else if (overwriteConflicts && current != entry.getValue().vote()) {
                toUpsert.add(entry.getValue());
            }
        }
        return new TagVotePlan(toUpsert);
    }

    private List<Review> fetchAllExistingReviews(UserId userId) {
        List<Review> all = new ArrayList<>();
        int offset = 0;
        while (all.size() < MAX_EXISTING_REVIEWS_SCAN) {
            int remaining = MAX_EXISTING_REVIEWS_SCAN - all.size();
            int limit = Math.min(REVIEW_PAGE_SIZE, remaining);
            List<Review> page = reviewRepository.findReviewsByUser(userId, limit, offset);
            all.addAll(page);
            if (page.size() < limit) {
                break;
            }
            offset += page.size();
        }
        return all;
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
        return refs;
    }

    private static Rating normalizeRating(BigDecimal raw) {
        BigDecimal rounded = raw.setScale(1, RoundingMode.HALF_UP);
        return Rating.ofOneDecimal(rounded);
    }

    private static WatchlistVisibility parseVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return WatchlistVisibility.PRIVATE;
        }
        return WatchlistVisibility.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }

    private static WatchlistTagHierarchy buildSafeHierarchy(List<TagSlug> rawTags, List<TagLink> rawLinks) {
        Set<TagSlug> boundedTags = new LinkedHashSet<>();
        for (TagSlug slug : rawTags) {
            if (slug != null && boundedTags.size() < WatchlistTagHierarchy.MAX_TAGS_PER_WATCHLIST) {
                boundedTags.add(slug);
            }
        }
        List<TagSlug> tagList = List.copyOf(boundedTags);
        List<TagLink> acceptedLinks = new ArrayList<>();
        for (TagLink link : rawLinks) {
            if (link == null || !boundedTags.contains(link.parentSlug()) || !boundedTags.contains(link.childSlug())) {
                continue;
            }
            List<TagLink> candidate = new ArrayList<>(acceptedLinks);
            candidate.add(link);
            try {
                new WatchlistTagHierarchy(tagList, candidate);
                acceptedLinks.add(link);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return new WatchlistTagHierarchy(tagList, acceptedLinks);
    }

    private String generateUniqueShareCode() {
        for (int attempt = 0; attempt < 3; attempt++) {
            byte[] bytes = new byte[SHARE_CODE_BYTES];
            RANDOM.nextBytes(bytes);
            String candidate = HexFormat.of().formatHex(bytes);
            if (watchlistRepository.findByShareCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate a unique share code");
    }

    private static String defaultLabelFromSlug(String slug) {
        String[] parts = slug.split("-");
        StringBuilder sb = new StringBuilder(slug.length());
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.isEmpty() ? slug : sb.toString();
    }

    private record PreferencePlan(
            QueryFlavor nextQueryFlavor,
            RegionCode nextWatchRegion,
            boolean updateWatchRegion,
            Set<UserSubscription> nextSubscriptions,
            boolean replaceSubscriptions,
            boolean preferencesChanged,
            int addedStreamingCount
    ) {
    }

    private record ProgressPlan(
            List<MediaItem> toMarkSeen,
            List<MediaItem> toMarkInProgress,
            int toAddCount,
            int toUpdateCount
    ) {
    }

    private record RatingWrite(MediaId mediaId, Rating rating, Instant updatedAt) {
    }

    private record RatingPlan(List<RatingWrite> writes, int toAddCount, int toUpdateCount) {
    }

    private record ReviewPlan(List<Review> reviewsToInsert, int duplicateCount) {
    }

    private record ReviewDedupeKey(MediaId mediaId, LocalDate watchedAt, String rating, String reviewText) {
        private static ReviewDedupeKey from(MediaId mediaId, LocalDate watchedAt, Rating rating, String text) {
            String normalizedRating = rating == null ? "" : rating.value().setScale(1, RoundingMode.HALF_UP).toPlainString();
            String normalizedText = text == null ? "" : text.trim();
            return new ReviewDedupeKey(mediaId, watchedAt, normalizedRating, normalizedText);
        }
    }

    private enum WatchlistActionKind {
        CREATE,
        MERGE,
        OVERWRITE
    }

    private static final class WatchlistAction {
        private final WatchlistActionKind kind;
        private final Watchlist existingWatchlist;
        private final String name;
        private final WatchlistVisibility targetVisibility;
        private final List<MediaId> finalItems;
        private final WatchlistTagHierarchy tagHierarchy;
        private final boolean pinRequested;
        private boolean pinGranted;

        private WatchlistAction(
                WatchlistActionKind kind,
                Watchlist existingWatchlist,
                String name,
                WatchlistVisibility targetVisibility,
                List<MediaId> finalItems,
                WatchlistTagHierarchy tagHierarchy,
                boolean pinRequested
        ) {
            this.kind = kind;
            this.existingWatchlist = existingWatchlist;
            this.name = name;
            this.targetVisibility = targetVisibility;
            this.finalItems = finalItems;
            this.tagHierarchy = tagHierarchy;
            this.pinRequested = pinRequested;
        }

        private WatchlistActionKind kind() {
            return kind;
        }

        private Watchlist existingWatchlist() {
            return existingWatchlist;
        }

        private String name() {
            return name;
        }

        private WatchlistVisibility targetVisibility() {
            return targetVisibility;
        }

        private List<MediaId> finalItems() {
            return finalItems;
        }

        private WatchlistTagHierarchy tagHierarchy() {
            return tagHierarchy;
        }

        private boolean pinRequested() {
            return pinRequested;
        }

        private void grantPin() {
            this.pinGranted = true;
        }

        private boolean shouldPin() {
            return pinGranted;
        }
    }

    private record WatchlistImportPlan(
            List<WatchlistAction> actions,
            int toCreateCount,
            int toMergeCount,
            int toOverwriteCount
    ) {
    }

    private record SubscribedTarget(WatchlistId watchlistId, boolean pinRequested) {
    }

    private record SubscriptionPlan(List<WatchlistId> toSubscribeIds, List<SubscribedTarget> targets) {
    }

    private record TagVotePlan(List<UserTagVote> votesToUpsert) {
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
            TagVotePlan tagVotePlan
    ) {
    }
}
