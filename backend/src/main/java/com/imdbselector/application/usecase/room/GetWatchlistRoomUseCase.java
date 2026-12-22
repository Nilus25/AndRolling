package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class GetWatchlistRoomUseCase {
    public static final int DEFAULT_SUGGESTIONS_LIMIT = 50;
    public static final int DEFAULT_COMMENTS_LIMIT = 50;
    public static final int MAX_PAGE_LIMIT = 100;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;

    public GetWatchlistRoomUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public WatchlistRoomView execute(
            UserId actorId,
            WatchlistId watchlistId,
            SuggestionStatus suggestionStatusFilter,
            int suggestionsLimit,
            int suggestionsOffset,
            int commentsLimit,
            int commentsOffset
    ) {
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        int effectiveSuggestionsLimit = clampLimit(suggestionsLimit, DEFAULT_SUGGESTIONS_LIMIT);
        int effectiveSuggestionsOffset = Math.max(0, suggestionsOffset);
        int effectiveCommentsLimit = clampLimit(commentsLimit, DEFAULT_COMMENTS_LIMIT);
        int effectiveCommentsOffset = Math.max(0, commentsOffset);

        Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                actorId,
                watchlistId
        );

        boolean actorIsAdmin = isAdmin(actorId);
        boolean owned = watchlist.isOwnedBy(actorId);
        boolean isCollaboratorEditor = !owned
                && WatchlistAccess.canEdit(watchlist, friendshipRepository, directShareRepository, actorId);
        boolean canModerate = watchlist.official() ? actorIsAdmin : (owned || actorIsAdmin);
        boolean canModerateSuggestions = watchlist.official()
                ? actorIsAdmin
                : (owned || isCollaboratorEditor || actorIsAdmin);
        boolean canToggleRoom = watchlist.official() ? actorIsAdmin : owned;
        boolean canContribute = actorId != null && watchlist.roomsEnabled();

        List<WatchlistSuggestion> suggestions = roomRepository.findSuggestionsByWatchlist(
                watchlistId,
                suggestionStatusFilter,
                effectiveSuggestionsLimit,
                effectiveSuggestionsOffset
        );
        int pendingCount = roomRepository.countSuggestionsByWatchlist(watchlistId, SuggestionStatus.PENDING);
        int totalSuggestions = suggestionStatusFilter == SuggestionStatus.PENDING
                ? pendingCount
                : roomRepository.countSuggestionsByWatchlist(watchlistId, suggestionStatusFilter);

        List<WatchlistComment> comments = roomRepository.findCommentsByWatchlist(
                watchlistId,
                effectiveCommentsLimit,
                effectiveCommentsOffset
        );
        int totalComments = roomRepository.countCommentsByWatchlist(watchlistId);

        Set<UserId> userIdsToLookup = new LinkedHashSet<>();
        if (watchlist.ownerUserId() != null) {
            userIdsToLookup.add(watchlist.ownerUserId());
        }
        Set<MediaId> mediaIdsToLookup = new LinkedHashSet<>();
        List<WatchlistSuggestionId> suggestionIds = new ArrayList<>(suggestions.size());
        for (WatchlistSuggestion suggestion : suggestions) {
            userIdsToLookup.add(suggestion.authorUserId());
            if (suggestion.resolvedByUserId() != null) {
                userIdsToLookup.add(suggestion.resolvedByUserId());
            }
            mediaIdsToLookup.add(suggestion.mediaId());
            suggestionIds.add(suggestion.id());
        }
        for (WatchlistComment comment : comments) {
            userIdsToLookup.add(comment.authorUserId());
        }

        Map<UserId, String> userNames = userIdsToLookup.isEmpty()
                ? Map.of()
                : userRepository.findNamesByIds(userIdsToLookup);
        Map<UserId, Boolean> adminByUserId = resolveAdminFlags(comments);

        Map<MediaId, MediaItem> mediaById = mediaIdsToLookup.isEmpty()
                ? Map.of()
                : mediaItemRepository.findByIds(mediaIdsToLookup).stream()
                        .collect(Collectors.toMap(MediaItem::id, item -> item, (a, b) -> a));

        Set<WatchlistSuggestionId> viewerVotedIds = actorId == null || suggestionIds.isEmpty()
                ? Set.of()
                : roomRepository.findVotedSuggestionIds(actorId, suggestionIds);
        Set<MediaId> watchlistMediaIds = new HashSet<>(watchlist.mediaItemIds());

        List<WatchlistRoomView.SuggestionItemView> suggestionViews = new ArrayList<>(suggestions.size());
        for (WatchlistSuggestion suggestion : suggestions) {
            MediaItem media = mediaById.get(suggestion.mediaId());
            if (media == null) {
                continue;
            }
            boolean isAuthor = suggestion.isAuthoredBy(actorId);
            boolean canWithdraw = actorId != null
                    && ((isAuthor && suggestion.isPending()) || canModerate);
            suggestionViews.add(new WatchlistRoomView.SuggestionItemView(
                    suggestion.id(),
                    suggestion.watchlistId(),
                    media,
                    suggestion.authorUserId(),
                    userNames.getOrDefault(suggestion.authorUserId(), "Unknown"),
                    suggestion.note() == null ? null : suggestion.note().value(),
                    suggestion.status(),
                    suggestion.voteCount(),
                    viewerVotedIds.contains(suggestion.id()),
                    watchlistMediaIds.contains(suggestion.mediaId()),
                    canWithdraw,
                    canModerateSuggestions,
                    suggestion.resolvedByUserId() == null
                            ? null
                            : userNames.getOrDefault(suggestion.resolvedByUserId(), "Unknown"),
                    suggestion.resolvedAt(),
                    suggestion.createdAt()
            ));
        }

        List<WatchlistRoomView.CommentItemView> commentViews = new ArrayList<>(comments.size());
        for (WatchlistComment comment : comments) {
            boolean isAuthor = comment.isAuthoredBy(actorId);
            boolean authorIsOwner = watchlist.isOwnedBy(comment.authorUserId());
            boolean authorIsAdmin = Boolean.TRUE.equals(adminByUserId.get(comment.authorUserId()));
            commentViews.add(new WatchlistRoomView.CommentItemView(
                    comment.id(),
                    comment.watchlistId(),
                    comment.authorUserId(),
                    userNames.getOrDefault(comment.authorUserId(), "Unknown"),
                    authorIsOwner,
                    authorIsAdmin,
                    comment.body().value(),
                    comment.isEdited(),
                    isAuthor,
                    isAuthor || canModerate,
                    comment.createdAt(),
                    comment.updatedAt()
            ));
        }

        String ownerName = watchlist.official()
                ? SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME
                : userNames.getOrDefault(watchlist.ownerUserId(), "Unknown");

        return new WatchlistRoomView(
                watchlist.id(),
                watchlist.name(),
                ownerName,
                watchlist.visibility(),
                watchlist.official(),
                owned,
                watchlist.roomsEnabled(),
                canModerate,
                canToggleRoom,
                canContribute,
                pendingCount,
                totalSuggestions,
                totalComments,
                List.copyOf(suggestionViews),
                List.copyOf(commentViews)
        );
    }

    private boolean isAdmin(UserId actorId) {
        if (actorId == null) {
            return false;
        }
        Optional<User> user = userRepository.findById(actorId);
        return user.isPresent() && user.get().role() == UserRole.ADMIN;
    }

    private Map<UserId, Boolean> resolveAdminFlags(List<WatchlistComment> comments) {
        if (comments.isEmpty()) {
            return Map.of();
        }
        Set<UserId> authorIds = comments.stream()
                .map(WatchlistComment::authorUserId)
                .collect(Collectors.toSet());
        Map<UserId, Boolean> flags = new HashMap<>(authorIds.size());
        for (UserId authorId : authorIds) {
            Optional<User> user = userRepository.findById(authorId);
            flags.put(authorId, user.isPresent() && user.get().role() == UserRole.ADMIN);
        }
        return flags;
    }

    private static int clampLimit(int requested, int fallback) {
        if (requested <= 0) {
            return fallback;
        }
        return Math.min(requested, MAX_PAGE_LIMIT);
    }
}
