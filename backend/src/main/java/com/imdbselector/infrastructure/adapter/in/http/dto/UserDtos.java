package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.user.AccountImportReport;
import com.imdbselector.application.usecase.user.ImdbRatingsImportReport;
import com.imdbselector.application.usecase.user.LetterboxdImportJobStatus;
import com.imdbselector.application.usecase.user.LetterboxdImportOptions;
import com.imdbselector.application.usecase.user.LetterboxdImportPreview;
import com.imdbselector.application.usecase.user.LetterboxdImportReport;
import com.imdbselector.application.usecase.user.UserBackupDocument;
import com.imdbselector.application.usecase.user.UserDetails;
import com.imdbselector.application.usecase.user.UserExportData;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.UserTagVote;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {
    }

    public record UpdatePreferencesRequest(String queryFlavor, String watchRegion) {
        public UpdatePreferencesRequest(String queryFlavor) {
            this(queryFlavor, null);
        }
    }

    public record SubscriptionDto(int providerId, String regionCode) {
        public static SubscriptionDto from(UserSubscription subscription) {
            return new SubscriptionDto(subscription.providerId(), subscription.regionCode().value());
        }
    }

    public record UpdateSubscriptionsRequest(List<SubscriptionDto> subscriptions) {
    }

    public record WatchStatusRequest(String status) {
    }

    public record UserResponse(
            UUID id,
            String name,
            String role,
            UUID lastGeneratedMediaId,
            Instant lastGeneratedAt,
            int seenCount,
            int inProgressCount,
            String queryFlavor,
            String watchRegion,
            List<SubscriptionDto> subscriptions
    ) {
        public static UserResponse from(User user) {
            return new UserResponse(
                    user.id().value(),
                    user.name(),
                    user.role().name(),
                    user.lastGeneratedMediaId() == null ? null : user.lastGeneratedMediaId().value(),
                    user.lastGeneratedAt(),
                    user.seenMediaIds().size(),
                    user.inProgressMediaIds().size(),
                    user.queryFlavor().name(),
                    user.watchRegion() == null ? null : user.watchRegion().value(),
                    user.subscriptions().stream()
                            .map(SubscriptionDto::from)
                            .sorted(Comparator.comparing(SubscriptionDto::regionCode)
                                    .thenComparingInt(SubscriptionDto::providerId))
                            .toList()
            );
        }
    }

    public record UserDetailsResponse(
            UUID id,
            String name,
            String role,
            String queryFlavor,
            String watchRegion,
            List<SubscriptionDto> subscriptions,
            MediaItemResponse unseenLastGeneratedPrompt,
            List<MediaItemResponse> seenItems,
            List<MediaItemResponse> inProgressItems
    ) {
        public static UserDetailsResponse from(UserDetails details) {
            return new UserDetailsResponse(
                    details.user().id().value(),
                    details.user().name(),
                    details.user().role().name(),
                    details.user().queryFlavor().name(),
                    details.user().watchRegion() == null ? null : details.user().watchRegion().value(),
                    details.user().subscriptions().stream()
                            .map(SubscriptionDto::from)
                            .sorted(Comparator.comparing(SubscriptionDto::regionCode)
                                    .thenComparingInt(SubscriptionDto::providerId))
                            .toList(),
                    details.unseenLastGeneratedPrompt().map(MediaItemResponse::from).orElse(null),
                    details.seenItems().stream().map(MediaItemResponse::from).toList(),
                    details.inProgressItems().stream().map(MediaItemResponse::from).toList()
            );
        }
    }

    public record TitleRefDto(
            String imdbId,
            Long tmdbId,
            String mediaType,
            String title,
            Integer year
    ) {
        public static TitleRefDto from(TitleRef ref) {
            return new TitleRefDto(
                    ref.imdbId() == null ? null : ref.imdbId().value(),
                    ref.tmdbId(),
                    ref.mediaType() == null ? null : ref.mediaType().label(),
                    ref.title(),
                    ref.year()
            );
        }

        public static TitleRefDto from(MediaItem item) {
            return from(TitleRef.from(item));
        }

        public TitleRef toDomain() {
            ImdbId parsedImdb = (imdbId == null || imdbId.isBlank()) ? null : new ImdbId(imdbId.trim());
            MediaType parsedType = (mediaType == null || mediaType.isBlank()) ? null : MediaType.fromLabel(mediaType);
            return new TitleRef(parsedImdb, tmdbId, parsedType, title, year);
        }
    }

    public record BackupPreferencesDto(
            String queryFlavor,
            String watchRegion,
            List<SubscriptionDto> subscriptions
    ) {
    }

    public record BackupProgressDto(
            TitleRefDto media,
            String status
    ) {
    }

    public record BackupRatingDto(
            TitleRefDto media,
            BigDecimal rating,
            Instant updatedAt
    ) {
    }

    public record BackupReviewDto(
            TitleRefDto media,
            LocalDate watchedAt,
            BigDecimal rating,
            String reviewText,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record BackupTagLinkDto(
            String parentSlug,
            String childSlug
    ) {
    }

    public record BackupLiveSourceDto(
            String kind,
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            String virtualKind
    ) {
    }

    public record BackupWatchlistDto(
            String name,
            String visibility,
            boolean pinned,
            List<String> tags,
            List<BackupTagLinkDto> tagLinks,
            List<TitleRefDto> items,
            Boolean roomsEnabled,
            String liveOperator,
            List<BackupLiveSourceDto> liveSources
    ) {
        public BackupWatchlistDto(
                String name,
                String visibility,
                boolean pinned,
                List<String> tags,
                List<BackupTagLinkDto> tagLinks,
                List<TitleRefDto> items
        ) {
            this(name, visibility, pinned, tags, tagLinks, items, Boolean.TRUE, null, List.of());
        }

        public BackupWatchlistDto(
                String name,
                String visibility,
                boolean pinned,
                List<String> tags,
                List<BackupTagLinkDto> tagLinks,
                List<TitleRefDto> items,
                Boolean roomsEnabled
        ) {
            this(name, visibility, pinned, tags, tagLinks, items, roomsEnabled, null, List.of());
        }
    }

    public record BackupSubscribedWatchlistDto(
            UUID watchlistId,
            String name,
            String ownerName,
            boolean pinned
    ) {
    }

    public record BackupTagVoteDto(
            TitleRefDto media,
            String tagSlug,
            String tagLabel,
            short vote
    ) {
        public BackupTagVoteDto(TitleRefDto media, String tagSlug, short vote) {
            this(media, tagSlug, null, vote);
        }
    }

    public record BackupDirectWatchlistShareDto(
            String watchlistName,
            String recipientUsername,
            String role
    ) {
        public BackupDirectWatchlistShareDto(String watchlistName, String recipientUsername) {
            this(watchlistName, recipientUsername, null);
        }
    }

    public record BackupRoomCommentDto(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            String body,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record BackupRoomSuggestionDto(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            TitleRefDto media,
            String note,
            String status,
            Instant createdAt
    ) {
    }

    public record BackupRoomSuggestionVoteDto(
            UUID suggestionId,
            UUID watchlistId,
            TitleRefDto media
    ) {
    }

    public record BackupLikedWatchlistDto(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            Instant likedAt
    ) {
    }

    public record UserExportResponse(
            int schemaVersion,
            Instant exportedAt,
            String username,
            String friendCode,
            BackupPreferencesDto preferences,
            List<BackupProgressDto> watchProgress,
            List<BackupRatingDto> ratings,
            List<BackupReviewDto> reviews,
            List<BackupWatchlistDto> watchlists,
            List<BackupSubscribedWatchlistDto> subscribedWatchlists,
            List<BackupTagVoteDto> tagVotes,
            List<String> friends,
            List<BackupDirectWatchlistShareDto> directWatchlistShares,
            List<BackupRoomCommentDto> roomComments,
            List<BackupRoomSuggestionDto> roomSuggestions,
            List<BackupRoomSuggestionVoteDto> roomSuggestionVotes,
            List<BackupLikedWatchlistDto> likedWatchlists
    ) {
        public static UserExportResponse from(UserExportData data) {
            User user = data.user();
            Map<MediaId, MediaItem> mediaLookup = new LinkedHashMap<>(data.mediaById());
            for (MediaItem item : data.seenMovies()) {
                mediaLookup.putIfAbsent(item.id(), item);
            }
            for (MediaItem item : data.inProgressItems()) {
                mediaLookup.putIfAbsent(item.id(), item);
            }
            for (UserExportData.OwnedWatchlistExport owned : data.ownedWatchlists()) {
                for (MediaItem item : owned.items()) {
                    mediaLookup.putIfAbsent(item.id(), item);
                }
            }

            List<SubscriptionDto> subs = user.subscriptions().stream()
                    .map(SubscriptionDto::from)
                    .sorted(Comparator.comparing(SubscriptionDto::regionCode)
                            .thenComparingInt(SubscriptionDto::providerId))
                    .toList();
            BackupPreferencesDto preferences = new BackupPreferencesDto(
                    user.queryFlavor().name(),
                    user.watchRegion() == null ? null : user.watchRegion().value(),
                    subs
            );

            List<BackupProgressDto> watchProgress = new ArrayList<>();
            for (MediaItem item : data.seenMovies()) {
                watchProgress.add(new BackupProgressDto(TitleRefDto.from(item), ProgressStatus.SEEN.name()));
            }
            for (MediaItem item : data.inProgressItems()) {
                watchProgress.add(new BackupProgressDto(TitleRefDto.from(item), ProgressStatus.IN_PROGRESS.name()));
            }

            List<BackupRatingDto> ratings = new ArrayList<>();
            for (UserMediaRating rating : data.ratings()) {
                MediaItem item = mediaLookup.get(rating.mediaId());
                if (item != null) {
                    ratings.add(new BackupRatingDto(TitleRefDto.from(item), rating.rating().value(), rating.updatedAt()));
                }
            }

            List<BackupReviewDto> reviews = new ArrayList<>();
            for (Review review : data.reviews()) {
                MediaItem item = mediaLookup.get(review.mediaId());
                if (item != null) {
                    reviews.add(new BackupReviewDto(
                            TitleRefDto.from(item),
                            review.watchedAt(),
                            review.rating() == null ? null : review.rating().value(),
                            review.reviewText() == null ? null : review.reviewText().value(),
                            review.createdAt(),
                            review.updatedAt()
                    ));
                }
            }

            List<BackupWatchlistDto> watchlists = data.ownedWatchlists().stream()
                    .map(owned -> {
                        Watchlist wl = owned.watchlist();
                        List<BackupLiveSourceDto> mappedLiveSources = owned.liveSources().stream()
                                .map(src -> new BackupLiveSourceDto(
                                        src.kind(),
                                        src.watchlistId() == null ? null : src.watchlistId().value(),
                                        src.watchlistName(),
                                        src.ownerName(),
                                        src.virtualKind() == null ? null : src.virtualKind().name()
                                ))
                                .toList();
                        return new BackupWatchlistDto(
                                wl.name(),
                                wl.visibility().name(),
                                owned.pinned(),
                                owned.tags().stream().map(TagSlug::value).toList(),
                                owned.tagLinks().stream()
                                        .map(link -> new BackupTagLinkDto(link.parentSlug().value(), link.childSlug().value()))
                                        .toList(),
                                owned.items().stream().map(TitleRefDto::from).toList(),
                                wl.roomsEnabled(),
                                owned.liveOperator() == null ? null : owned.liveOperator().name(),
                                mappedLiveSources
                        );
                    })
                    .toList();

            List<BackupSubscribedWatchlistDto> subscribedWatchlists = data.subscriptions().stream()
                    .map(summary -> new BackupSubscribedWatchlistDto(
                            summary.watchlist().id().value(),
                            summary.watchlist().name(),
                            summary.ownerName(),
                            summary.pinned()
                    ))
                    .toList();

            List<BackupTagVoteDto> tagVotes = new ArrayList<>();
            for (UserTagVote tagVote : data.tagVotes()) {
                MediaItem item = mediaLookup.get(tagVote.mediaId());
                if (item != null) {
                    tagVotes.add(new BackupTagVoteDto(
                            TitleRefDto.from(item),
                            tagVote.tagSlug().value(),
                            tagVote.tagLabel(),
                            tagVote.vote()
                    ));
                }
            }

            List<BackupDirectWatchlistShareDto> directShares = data.directWatchlistShares().stream()
                    .map(share -> new BackupDirectWatchlistShareDto(
                            share.watchlistName(),
                            share.recipientUsername(),
                            share.role().name()))
                    .toList();

            List<BackupRoomCommentDto> roomComments = data.roomComments().stream()
                    .map(comment -> new BackupRoomCommentDto(
                            comment.watchlistId().value(),
                            comment.watchlistName(),
                            comment.ownerName(),
                            comment.body(),
                            comment.createdAt(),
                            comment.updatedAt()
                    ))
                    .toList();

            List<BackupRoomSuggestionDto> roomSuggestions = new ArrayList<>();
            for (UserExportData.RoomSuggestionExport suggestion : data.roomSuggestions()) {
                MediaItem item = mediaLookup.get(suggestion.mediaId());
                if (item != null) {
                    roomSuggestions.add(new BackupRoomSuggestionDto(
                            suggestion.watchlistId().value(),
                            suggestion.watchlistName(),
                            suggestion.ownerName(),
                            TitleRefDto.from(item),
                            suggestion.note(),
                            suggestion.status().name(),
                            suggestion.createdAt()
                    ));
                }
            }

            List<BackupRoomSuggestionVoteDto> roomSuggestionVotes = new ArrayList<>();
            for (UserExportData.RoomSuggestionVoteExport vote : data.roomSuggestionVotes()) {
                MediaItem item = mediaLookup.get(vote.mediaId());
                if (item != null) {
                    roomSuggestionVotes.add(new BackupRoomSuggestionVoteDto(
                            vote.suggestionId().value(),
                            vote.watchlistId().value(),
                            TitleRefDto.from(item)
                    ));
                }
            }

            List<BackupLikedWatchlistDto> likedWatchlists = data.likedWatchlists().stream()
                    .map(like -> new BackupLikedWatchlistDto(
                            like.watchlistId().value(),
                            like.watchlistName(),
                            like.ownerName(),
                            like.likedAt()
                    ))
                    .toList();

            return new UserExportResponse(
                    UserBackupDocument.SUPPORTED_SCHEMA_VERSION,
                    data.exportedAt(),
                    user.name(),
                    user.friendCode() == null ? null : user.friendCode().value(),
                    preferences,
                    List.copyOf(watchProgress),
                    List.copyOf(ratings),
                    List.copyOf(reviews),
                    watchlists,
                    subscribedWatchlists,
                    List.copyOf(tagVotes),
                    data.friendUsernames(),
                    directShares,
                    roomComments,
                    List.copyOf(roomSuggestions),
                    List.copyOf(roomSuggestionVotes),
                    likedWatchlists
            );
        }
    }

    public record UserBackupImportPayload(
            int schemaVersion,
            Instant exportedAt,
            String username,
            String friendCode,
            BackupPreferencesDto preferences,
            List<BackupProgressDto> watchProgress,
            List<BackupRatingDto> ratings,
            List<BackupReviewDto> reviews,
            List<BackupWatchlistDto> watchlists,
            List<BackupSubscribedWatchlistDto> subscribedWatchlists,
            List<BackupTagVoteDto> tagVotes,
            List<String> friends,
            List<BackupDirectWatchlistShareDto> directWatchlistShares,
            List<BackupRoomCommentDto> roomComments,
            List<BackupRoomSuggestionDto> roomSuggestions,
            List<BackupRoomSuggestionVoteDto> roomSuggestionVotes,
            List<BackupLikedWatchlistDto> likedWatchlists
    ) {
        public UserBackupDocument toDocument() {
            UserBackupDocument.Preferences mappedPrefs = preferences == null
                    ? null
                    : new UserBackupDocument.Preferences(
                            preferences.queryFlavor(),
                            preferences.watchRegion(),
                            preferences.subscriptions() == null
                                    ? List.of()
                                    : preferences.subscriptions().stream()
                                            .filter(s -> s != null)
                                            .map(s -> new UserBackupDocument.SubscriptionItem(s.providerId(), s.regionCode()))
                                            .toList()
                    );

            List<UserBackupDocument.ProgressEntry> mappedProgress = watchProgress == null
                    ? List.of()
                    : watchProgress.stream()
                            .filter(p -> p != null && p.media() != null && p.status() != null)
                            .map(p -> new UserBackupDocument.ProgressEntry(
                                    p.media().toDomain(),
                                    parseProgressStatus(p.status())
                            ))
                            .toList();

            List<UserBackupDocument.RatingEntry> mappedRatings = ratings == null
                    ? List.of()
                    : ratings.stream()
                            .filter(r -> r != null && r.media() != null)
                            .map(r -> new UserBackupDocument.RatingEntry(r.media().toDomain(), r.rating(), r.updatedAt()))
                            .toList();

            List<UserBackupDocument.ReviewEntry> mappedReviews = reviews == null
                    ? List.of()
                    : reviews.stream()
                            .filter(r -> r != null && r.media() != null)
                            .map(r -> new UserBackupDocument.ReviewEntry(
                                    r.media().toDomain(),
                                    r.watchedAt(),
                                    r.rating(),
                                    r.reviewText(),
                                    r.createdAt(),
                                    r.updatedAt()
                            ))
                            .toList();

            List<UserBackupDocument.WatchlistEntry> mappedWatchlists = watchlists == null
                    ? List.of()
                    : watchlists.stream()
                            .filter(w -> w != null)
                            .map(w -> new UserBackupDocument.WatchlistEntry(
                                    w.name(),
                                    w.visibility(),
                                    w.pinned(),
                                    w.tags(),
                                    w.tagLinks() == null
                                            ? List.of()
                                            : w.tagLinks().stream()
                                                    .filter(l -> l != null)
                                                    .map(l -> new UserBackupDocument.TagLinkEntry(l.parentSlug(), l.childSlug()))
                                                    .toList(),
                                    w.items() == null
                                            ? List.of()
                                            : w.items().stream()
                                                    .filter(i -> i != null)
                                                    .map(TitleRefDto::toDomain)
                                                    .toList(),
                                    w.roomsEnabled(),
                                    w.liveOperator(),
                                    w.liveSources() == null
                                            ? List.of()
                                            : w.liveSources().stream()
                                                    .filter(s -> s != null)
                                                    .map(s -> new UserBackupDocument.LiveSourceEntry(
                                                            s.kind(),
                                                            s.watchlistId(),
                                                            s.watchlistName(),
                                                            s.ownerName(),
                                                            s.virtualKind()
                                                    ))
                                                    .toList()
                            ))
                            .toList();

            List<UserBackupDocument.SubscribedWatchlistEntry> mappedSubs = subscribedWatchlists == null
                    ? List.of()
                    : subscribedWatchlists.stream()
                            .filter(s -> s != null)
                            .map(s -> new UserBackupDocument.SubscribedWatchlistEntry(
                                    s.watchlistId(), s.name(), s.ownerName(), s.pinned()))
                            .toList();

            List<UserBackupDocument.TagVoteEntry> mappedVotes = tagVotes == null
                    ? List.of()
                    : tagVotes.stream()
                            .filter(v -> v != null && v.media() != null)
                            .map(v -> new UserBackupDocument.TagVoteEntry(
                                    v.media().toDomain(), v.tagSlug(), v.tagLabel(), v.vote()))
                            .toList();

            List<String> mappedFriends = friends == null
                    ? List.of()
                    : friends.stream()
                            .filter(name -> name != null && !name.isBlank())
                            .map(String::trim)
                            .toList();

            List<UserBackupDocument.DirectWatchlistShareEntry> mappedDirectShares = directWatchlistShares == null
                    ? List.of()
                    : directWatchlistShares.stream()
                            .filter(s -> s != null)
                            .map(s -> new UserBackupDocument.DirectWatchlistShareEntry(
                                    s.watchlistName(), s.recipientUsername(), s.role()))
                            .toList();

            List<UserBackupDocument.RoomCommentEntry> mappedRoomComments = roomComments == null
                    ? List.of()
                    : roomComments.stream()
                            .filter(c -> c != null)
                            .map(c -> new UserBackupDocument.RoomCommentEntry(
                                    c.watchlistId(),
                                    c.watchlistName(),
                                    c.ownerName(),
                                    c.body(),
                                    c.createdAt(),
                                    c.updatedAt()
                            ))
                            .toList();

            List<UserBackupDocument.RoomSuggestionEntry> mappedRoomSuggestions = roomSuggestions == null
                    ? List.of()
                    : roomSuggestions.stream()
                            .filter(s -> s != null && s.media() != null)
                            .map(s -> new UserBackupDocument.RoomSuggestionEntry(
                                    s.watchlistId(),
                                    s.watchlistName(),
                                    s.ownerName(),
                                    s.media().toDomain(),
                                    s.note(),
                                    s.status(),
                                    s.createdAt()
                            ))
                            .toList();

            List<UserBackupDocument.RoomSuggestionVoteEntry> mappedRoomVotes = roomSuggestionVotes == null
                    ? List.of()
                    : roomSuggestionVotes.stream()
                            .filter(v -> v != null && v.suggestionId() != null)
                            .map(v -> new UserBackupDocument.RoomSuggestionVoteEntry(
                                    v.suggestionId(),
                                    v.watchlistId(),
                                    v.media() == null ? null : v.media().toDomain()
                            ))
                            .toList();

            List<UserBackupDocument.LikedWatchlistEntry> mappedLikedWatchlists = likedWatchlists == null
                    ? List.of()
                    : likedWatchlists.stream()
                            .filter(like -> like != null && like.watchlistId() != null)
                            .map(like -> new UserBackupDocument.LikedWatchlistEntry(
                                    like.watchlistId(),
                                    like.watchlistName(),
                                    like.ownerName(),
                                    like.likedAt()
                            ))
                            .toList();

            return new UserBackupDocument(
                    schemaVersion,
                    exportedAt,
                    username,
                    friendCode,
                    mappedPrefs,
                    mappedProgress,
                    mappedRatings,
                    mappedReviews,
                    mappedWatchlists,
                    mappedSubs,
                    mappedVotes,
                    mappedFriends,
                    mappedDirectShares,
                    mappedRoomComments,
                    mappedRoomSuggestions,
                    mappedRoomVotes,
                    mappedLikedWatchlists
            );
        }

        private static ProgressStatus parseProgressStatus(String raw) {
            try {
                return ProgressStatus.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid progress status: " + raw);
            }
        }
    }

    public record AccountImportReportResponse(
            boolean dryRun,
            boolean overwriteConflicts,
            boolean preferencesWillUpdate,
            int streamingSubscriptionsToAdd,
            int watchlistsToCreate,
            int watchlistsToMerge,
            int watchlistsToOverwrite,
            int watchStatusToAdd,
            int watchStatusToUpdate,
            int ratingsToAdd,
            int ratingsToUpdate,
            int reviewsToAdd,
            int reviewsSkippedAsDuplicate,
            int subscriptionsToAdd,
            int pinsToAdd,
            int pinsSkippedDueToLimit,
            int tagVotesToApply,
            int friendsAccepted,
            int friendRequestsSent,
            int friendsSkipped,
            int directSharesAdded,
            int directSharesSkipped,
            int roomCommentsAdded,
            int roomSuggestionsAdded,
            int roomVotesAdded,
            int roomItemsSkipped,
            int likedWatchlistsAdded,
            List<TitleRefDto> unresolvedTitles
    ) {
        public static AccountImportReportResponse from(AccountImportReport report) {
            return new AccountImportReportResponse(
                    report.dryRun(),
                    report.overwriteConflicts(),
                    report.preferencesWillUpdate(),
                    report.streamingSubscriptionsToAdd(),
                    report.watchlistsToCreate(),
                    report.watchlistsToMerge(),
                    report.watchlistsToOverwrite(),
                    report.watchStatusToAdd(),
                    report.watchStatusToUpdate(),
                    report.ratingsToAdd(),
                    report.ratingsToUpdate(),
                    report.reviewsToAdd(),
                    report.reviewsSkippedAsDuplicate(),
                    report.subscriptionsToAdd(),
                    report.pinsToAdd(),
                    report.pinsSkippedDueToLimit(),
                    report.tagVotesToApply(),
                    report.friendsAccepted(),
                    report.friendRequestsSent(),
                    report.friendsSkipped(),
                    report.directSharesAdded(),
                    report.directSharesSkipped(),
                    report.roomCommentsAdded(),
                    report.roomSuggestionsAdded(),
                    report.roomVotesAdded(),
                    report.roomItemsSkipped(),
                    report.likedWatchlistsAdded(),
                    report.unresolvedTitles().stream().map(TitleRefDto::from).toList()
            );
        }
    }

    public record ImdbRatingsImportReportResponse(
            boolean dryRun,
            boolean overwriteConflicts,
            int totalRows,
            int matchedInCatalog,
            int newlyCatalogedCount,
            int needsExternalLookup,
            int watchStatusToAdd,
            int ratingsToAdd,
            int ratingsToUpdate,
            int reviewsToAdd,
            int reviewsSkippedAsDuplicate,
            List<WatchlistDtos.SkippedImportItemResponse> skippedItems
    ) {
        public static ImdbRatingsImportReportResponse from(ImdbRatingsImportReport report) {
            return new ImdbRatingsImportReportResponse(
                    report.dryRun(),
                    report.overwriteConflicts(),
                    report.totalRows(),
                    report.matchedInCatalog(),
                    report.newlyCatalogedCount(),
                    report.needsExternalLookup(),
                    report.watchStatusToAdd(),
                    report.ratingsToAdd(),
                    report.ratingsToUpdate(),
                    report.reviewsToAdd(),
                    report.reviewsSkippedAsDuplicate(),
                    report.skippedItems().stream()
                            .map(WatchlistDtos.SkippedImportItemResponse::from)
                            .toList()
            );
        }
    }

    public record LetterboxdImportOptionsRequest(
            Boolean importWatched,
            Boolean importRatings,
            Boolean importDiaryAndReviews,
            Boolean importWatchlist,
            String watchlistName,
            List<String> selectedListSlugs,
            Boolean importListTags,
            Boolean includeOrphaned,
            Boolean overwriteConflicts
    ) {
        public LetterboxdImportOptions toDomainOptions() {
            return new LetterboxdImportOptions(
                    importWatched == null || importWatched,
                    importRatings == null || importRatings,
                    importDiaryAndReviews == null || importDiaryAndReviews,
                    importWatchlist == null || importWatchlist,
                    watchlistName,
                    selectedListSlugs,
                    Boolean.TRUE.equals(importListTags),
                    Boolean.TRUE.equals(includeOrphaned),
                    Boolean.TRUE.equals(overwriteConflicts)
            );
        }
    }

    public record LetterboxdDetectedListResponse(
            String slug,
            String name,
            int itemCount,
            List<String> tags
    ) {
        public static LetterboxdDetectedListResponse from(LetterboxdImportPreview.DetectedList list) {
            return new LetterboxdDetectedListResponse(list.slug(), list.name(), list.itemCount(), list.tags());
        }
    }

    public record LetterboxdImportPreviewResponse(
            int watchedCount,
            int ratingsCount,
            int diaryCount,
            int reviewsCount,
            int watchlistCount,
            int orphanedCount,
            List<LetterboxdDetectedListResponse> detectedLists,
            int uniqueTitles,
            int matchedInCatalog,
            int needsExternalLookup,
            int externalLookupCap,
            List<String> warnings
    ) {
        public static LetterboxdImportPreviewResponse from(LetterboxdImportPreview preview) {
            return new LetterboxdImportPreviewResponse(
                    preview.watchedCount(),
                    preview.ratingsCount(),
                    preview.diaryCount(),
                    preview.reviewsCount(),
                    preview.watchlistCount(),
                    preview.orphanedCount(),
                    preview.detectedLists().stream().map(LetterboxdDetectedListResponse::from).toList(),
                    preview.uniqueTitles(),
                    preview.matchedInCatalog(),
                    preview.needsExternalLookup(),
                    preview.externalLookupCap(),
                    preview.warnings()
            );
        }
    }

    public record LetterboxdUnresolvedTitleResponse(String title, Integer year, String reason) {
        public static LetterboxdUnresolvedTitleResponse from(LetterboxdImportReport.UnresolvedTitle item) {
            return new LetterboxdUnresolvedTitleResponse(item.title(), item.year(), item.reason());
        }
    }

    public record LetterboxdImportReportResponse(
            int matchedInCatalog,
            int newlyCataloged,
            int resolvedViaBoxdIt,
            int seenAdded,
            int ratingsAdded,
            int ratingsUpdated,
            int reviewsAdded,
            int reviewsSkippedAsDuplicate,
            int reviewsTruncated,
            int watchlistsCreated,
            int watchlistsUpdated,
            int watchlistItemsLinked,
            List<LetterboxdUnresolvedTitleResponse> unresolvedTitles,
            List<String> warnings
    ) {
        public static LetterboxdImportReportResponse from(LetterboxdImportReport report) {
            if (report == null) {
                return null;
            }
            return new LetterboxdImportReportResponse(
                    report.matchedInCatalog(),
                    report.newlyCataloged(),
                    report.resolvedViaBoxdIt(),
                    report.seenAdded(),
                    report.ratingsAdded(),
                    report.ratingsUpdated(),
                    report.reviewsAdded(),
                    report.reviewsSkippedAsDuplicate(),
                    report.reviewsTruncated(),
                    report.watchlistsCreated(),
                    report.watchlistsUpdated(),
                    report.watchlistItemsLinked(),
                    report.unresolvedTitles().stream().map(LetterboxdUnresolvedTitleResponse::from).toList(),
                    report.warnings()
            );
        }
    }

    public record LetterboxdImportJobStatusResponse(
            UUID jobId,
            String phase,
            int processedTitles,
            int totalTitlesToResolve,
            String currentStepLabel,
            Instant startedAt,
            Instant updatedAt,
            LetterboxdImportReportResponse report,
            String error
    ) {
        public static LetterboxdImportJobStatusResponse from(LetterboxdImportJobStatus status) {
            return new LetterboxdImportJobStatusResponse(
                    status.jobId(),
                    status.phase().name(),
                    status.processedTitles(),
                    status.totalTitlesToResolve(),
                    status.currentStepLabel(),
                    status.startedAt(),
                    status.updatedAt(),
                    LetterboxdImportReportResponse.from(status.report()),
                    status.error()
            );
        }
    }
}
