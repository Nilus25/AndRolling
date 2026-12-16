package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class ListRoomModerationItemsAdminUseCase {
    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;

    public record ModerationSuggestionItem(
            WatchlistSuggestionId id,
            WatchlistId watchlistId,
            String watchlistName,
            WatchlistVisibility watchlistVisibility,
            boolean officialWatchlist,
            String watchlistOwnerName,
            MediaId mediaId,
            String mediaTitle,
            Integer mediaReleaseYear,
            String mediaType,
            UserId authorUserId,
            String authorName,
            String note,
            SuggestionStatus status,
            int voteCount,
            Instant createdAt
    ) {
    }

    public record ModerationCommentItem(
            WatchlistCommentId id,
            WatchlistId watchlistId,
            String watchlistName,
            WatchlistVisibility watchlistVisibility,
            boolean officialWatchlist,
            String watchlistOwnerName,
            UserId authorUserId,
            String authorName,
            String body,
            boolean edited,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record ModerationQueueResult(
            List<ModerationSuggestionItem> suggestions,
            List<ModerationCommentItem> comments
    ) {
    }

    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistRoomRepository roomRepository;
    private final MediaItemRepository mediaItemRepository;

    public ListRoomModerationItemsAdminUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistRoomRepository roomRepository,
            MediaItemRepository mediaItemRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
    }

    public ModerationQueueResult execute(
            UserId actorId,
            WatchlistId optionalWatchlistId,
            SuggestionStatus optionalStatus,
            int limit,
            int offset
    ) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        int effectiveLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        int effectiveOffset = Math.max(0, offset);

        List<WatchlistSuggestion> suggestions = roomRepository.findRecentSuggestionsForAdmin(
                optionalWatchlistId,
                optionalStatus,
                effectiveLimit,
                effectiveOffset
        );
        List<WatchlistComment> comments = roomRepository.findRecentCommentsForAdmin(
                optionalWatchlistId,
                effectiveLimit,
                effectiveOffset
        );

        Set<WatchlistId> watchlistIds = new LinkedHashSet<>();
        Set<UserId> userIds = new LinkedHashSet<>();
        Set<MediaId> mediaIds = new LinkedHashSet<>();

        for (WatchlistSuggestion suggestion : suggestions) {
            watchlistIds.add(suggestion.watchlistId());
            userIds.add(suggestion.authorUserId());
            mediaIds.add(suggestion.mediaId());
        }
        for (WatchlistComment comment : comments) {
            watchlistIds.add(comment.watchlistId());
            userIds.add(comment.authorUserId());
        }

        Map<WatchlistId, Watchlist> watchlistsById = watchlistIds.isEmpty()
                ? Map.of()
                : watchlistRepository.findByIds(watchlistIds).stream()
                        .collect(Collectors.toMap(Watchlist::id, w -> w, (a, b) -> a));
        for (Watchlist watchlist : watchlistsById.values()) {
            if (watchlist.ownerUserId() != null) {
                userIds.add(watchlist.ownerUserId());
            }
        }

        Map<UserId, String> userNames = userIds.isEmpty() ? Map.of() : userRepository.findNamesByIds(userIds);
        Map<MediaId, MediaItem> mediaById = mediaIds.isEmpty()
                ? Map.of()
                : mediaItemRepository.findByIds(mediaIds).stream()
                        .collect(Collectors.toMap(MediaItem::id, m -> m, (a, b) -> a));

        List<ModerationSuggestionItem> suggestionItems = new ArrayList<>(suggestions.size());
        for (WatchlistSuggestion suggestion : suggestions) {
            Watchlist watchlist = watchlistsById.get(suggestion.watchlistId());
            MediaItem media = mediaById.get(suggestion.mediaId());
            String watchlistName = watchlist == null ? "(Deleted watchlist)" : watchlist.name();
            WatchlistVisibility visibility = watchlist == null ? WatchlistVisibility.PRIVATE : watchlist.visibility();
            boolean official = watchlist != null && watchlist.official();
            String ownerName = resolveOwnerName(watchlist, userNames);
            suggestionItems.add(new ModerationSuggestionItem(
                    suggestion.id(),
                    suggestion.watchlistId(),
                    watchlistName,
                    visibility,
                    official,
                    ownerName,
                    suggestion.mediaId(),
                    media == null ? "Unknown title" : media.title(),
                    media == null || media.releaseYear() == null ? null : media.releaseYear().value(),
                    media == null ? "Movie" : media.mediaType().label(),
                    suggestion.authorUserId(),
                    userNames.getOrDefault(suggestion.authorUserId(), "Unknown"),
                    suggestion.note() == null ? null : suggestion.note().value(),
                    suggestion.status(),
                    suggestion.voteCount(),
                    suggestion.createdAt()
            ));
        }

        List<ModerationCommentItem> commentItems = new ArrayList<>(comments.size());
        for (WatchlistComment comment : comments) {
            Watchlist watchlist = watchlistsById.get(comment.watchlistId());
            String watchlistName = watchlist == null ? "(Deleted watchlist)" : watchlist.name();
            WatchlistVisibility visibility = watchlist == null ? WatchlistVisibility.PRIVATE : watchlist.visibility();
            boolean official = watchlist != null && watchlist.official();
            String ownerName = resolveOwnerName(watchlist, userNames);
            commentItems.add(new ModerationCommentItem(
                    comment.id(),
                    comment.watchlistId(),
                    watchlistName,
                    visibility,
                    official,
                    ownerName,
                    comment.authorUserId(),
                    userNames.getOrDefault(comment.authorUserId(), "Unknown"),
                    comment.body().value(),
                    comment.isEdited(),
                    comment.createdAt(),
                    comment.updatedAt()
            ));
        }

        return new ModerationQueueResult(List.copyOf(suggestionItems), List.copyOf(commentItems));
    }

    private static String resolveOwnerName(Watchlist watchlist, Map<UserId, String> userNames) {
        if (watchlist == null) {
            return "Unknown";
        }
        if (watchlist.official()) {
            return SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME;
        }
        return watchlist.ownerUserId() == null
                ? "Unknown"
                : userNames.getOrDefault(watchlist.ownerUserId(), "Unknown");
    }
}
