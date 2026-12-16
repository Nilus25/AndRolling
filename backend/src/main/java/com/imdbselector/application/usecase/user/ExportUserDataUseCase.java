package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class ExportUserDataUseCase {
    private static final int REVIEW_PAGE_SIZE = 500;
    private static final int MAX_EXPORTED_REVIEWS = 20_000;

    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final MediaItemRepository mediaItemRepository;
    private final ReviewRepository reviewRepository;
    private final WatchlistPinRepository watchlistPinRepository;
    private final WatchlistTagRepository watchlistTagRepository;
    private final UserTagVoteRepository userTagVoteRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final Clock clock;

    public ExportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            Clock clock
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, mediaItemRepository, null, null, null, null, null, null, clock);
    }

    public ExportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            ReviewRepository reviewRepository,
            Clock clock
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, mediaItemRepository, reviewRepository, null, null, null, null, null, clock);
    }

    public ExportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            ReviewRepository reviewRepository,
            WatchlistPinRepository watchlistPinRepository,
            WatchlistTagRepository watchlistTagRepository,
            UserTagVoteRepository userTagVoteRepository,
            Clock clock
    ) {
        this(
                userRepository,
                watchlistRepository,
                subscriptionRepository,
                mediaItemRepository,
                reviewRepository,
                watchlistPinRepository,
                watchlistTagRepository,
                userTagVoteRepository,
                null,
                null,
                clock
        );
    }

    public ExportUserDataUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            MediaItemRepository mediaItemRepository,
            ReviewRepository reviewRepository,
            WatchlistPinRepository watchlistPinRepository,
            WatchlistTagRepository watchlistTagRepository,
            UserTagVoteRepository userTagVoteRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.reviewRepository = reviewRepository;
        this.watchlistPinRepository = watchlistPinRepository;
        this.watchlistTagRepository = watchlistTagRepository;
        this.userTagVoteRepository = userTagVoteRepository;
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.clock = Objects.requireNonNull(clock);
    }

    public UserExportData execute(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));

        List<Watchlist> owned = watchlistRepository.findByOwner(userId).stream()
                .filter(w -> !w.isDeleted())
                .toList();
        List<WatchlistId> subscribedIds = subscriptionRepository.findSubscribedWatchlistIds(userId);
        List<Watchlist> subscribed = watchlistRepository.findByIds(subscribedIds).stream()
                .filter(w -> !w.isDeleted()
                        && !w.isOwnedBy(userId)
                        && w.visibility() == WatchlistVisibility.PUBLIC)
                .toList();
        Map<UserId, String> ownerNames = WatchlistAccess.ownerNamesMap(userRepository, subscribed);

        Set<WatchlistId> pinnedIds = watchlistPinRepository == null
                ? Set.of()
                : watchlistPinRepository.findPinnedWatchlistIds(userId);

        List<WatchlistId> ownedIds = owned.stream().map(Watchlist::id).toList();
        Map<WatchlistId, List<Tag>> tagsByWatchlist = watchlistTagRepository == null || ownedIds.isEmpty()
                ? Map.of()
                : watchlistTagRepository.findTagsByWatchlistIds(ownedIds);
        Map<WatchlistId, List<TagLink>> linksByWatchlist = watchlistTagRepository == null || ownedIds.isEmpty()
                ? Map.of()
                : watchlistTagRepository.findTagLinksByWatchlistIds(ownedIds);

        List<Review> reviews = fetchAllReviews(userId);
        List<UserMediaRating> ratings = reviewRepository == null
                ? List.of()
                : reviewRepository.findAllUserRatings(userId);
        List<UserTagVote> tagVotes = userTagVoteRepository == null
                ? List.of()
                : userTagVoteRepository.findByUser(userId);

        Set<MediaId> allMediaIds = new LinkedHashSet<>(user.seenMediaIds());
        allMediaIds.addAll(user.inProgressMediaIds());
        for (Watchlist watchlist : owned) {
            allMediaIds.addAll(watchlist.mediaItemIds());
        }
        for (Review review : reviews) {
            allMediaIds.add(review.mediaId());
        }
        for (UserMediaRating rating : ratings) {
            allMediaIds.add(rating.mediaId());
        }
        for (UserTagVote tagVote : tagVotes) {
            allMediaIds.add(tagVote.mediaId());
        }

        Map<MediaId, MediaItem> mediaById = mediaItemRepository.findByIds(allMediaIds).stream()
                .collect(Collectors.toMap(MediaItem::id, item -> item, (a, b) -> a));

        List<MediaItem> seenMovies = user.seenMediaIds().stream()
                .map(mediaById::get)
                .filter(Objects::nonNull)
                .toList();

        List<MediaItem> inProgressItems = user.inProgressMediaIds().stream()
                .map(mediaById::get)
                .filter(Objects::nonNull)
                .toList();

        List<UserExportData.OwnedWatchlistExport> ownedExports = owned.stream()
                .map(w -> new UserExportData.OwnedWatchlistExport(
                        w,
                        w.mediaItemIds().stream()
                                .map(mediaById::get)
                                .filter(Objects::nonNull)
                                .toList(),
                        pinnedIds.contains(w.id()),
                        tagsByWatchlist.getOrDefault(w.id(), List.of()).stream()
                                .map(Tag::slug)
                                .toList(),
                        linksByWatchlist.getOrDefault(w.id(), List.of())
                ))
                .toList();

        List<UserExportData.SubscribedWatchlistSummary> subscriptionSummaries = subscribed.stream()
                .map(w -> new UserExportData.SubscribedWatchlistSummary(
                        w,
                        ownerNames.getOrDefault(w.ownerUserId(), "Unknown"),
                        pinnedIds.contains(w.id())
                ))
                .toList();

        List<String> friendUsernames = exportFriendUsernames(userId);
        List<UserExportData.DirectShareExport> directShares = exportDirectShares(userId, owned);

        return new UserExportData(
                clock.instant(),
                user,
                seenMovies,
                inProgressItems,
                ownedExports,
                subscriptionSummaries,
                reviews,
                ratings,
                tagVotes,
                mediaById,
                friendUsernames,
                directShares
        );
    }

    private List<String> exportFriendUsernames(UserId userId) {
        if (friendshipRepository == null) {
            return List.of();
        }
        Set<UserId> friendIds = friendshipRepository.findAcceptedFriendIds(userId);
        if (friendIds.isEmpty()) {
            return List.of();
        }
        return userRepository.findNamesByIds(friendIds).values().stream()
                .filter(Objects::nonNull)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private List<UserExportData.DirectShareExport> exportDirectShares(UserId userId, List<Watchlist> owned) {
        if (directShareRepository == null || owned.isEmpty()) {
            return List.of();
        }
        Map<WatchlistId, String> ownedNameById = new HashMap<>();
        for (Watchlist watchlist : owned) {
            if (!watchlist.official()) {
                ownedNameById.put(watchlist.id(), watchlist.name());
            }
        }
        List<DirectWatchlistShare> shares = directShareRepository.findBySharedBy(userId);
        if (shares.isEmpty()) {
            return List.of();
        }
        Set<UserId> recipientIds = shares.stream()
                .map(DirectWatchlistShare::recipientUserId)
                .collect(Collectors.toSet());
        Map<UserId, String> recipientNames = userRepository.findNamesByIds(recipientIds);

        List<UserExportData.DirectShareExport> exported = new ArrayList<>();
        for (DirectWatchlistShare share : shares) {
            String listName = ownedNameById.get(share.watchlistId());
            String recipientName = recipientNames.get(share.recipientUserId());
            if (listName != null && recipientName != null) {
                exported.add(new UserExportData.DirectShareExport(listName, recipientName));
            }
        }
        exported.sort(Comparator.comparing(UserExportData.DirectShareExport::watchlistName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(UserExportData.DirectShareExport::recipientUsername, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(exported);
    }

    private List<Review> fetchAllReviews(UserId userId) {
        if (reviewRepository == null) {
            return List.of();
        }
        List<Review> all = new ArrayList<>();
        int offset = 0;
        while (all.size() < MAX_EXPORTED_REVIEWS) {
            int remaining = MAX_EXPORTED_REVIEWS - all.size();
            int limit = Math.min(REVIEW_PAGE_SIZE, remaining);
            List<Review> page = reviewRepository.findReviewsByUser(userId, limit, offset);
            all.addAll(page);
            if (page.size() < limit) {
                break;
            }
            offset += page.size();
        }
        return List.copyOf(all);
    }
}
