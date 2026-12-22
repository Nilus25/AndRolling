package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.catalog.MediaDetailsView;
import com.imdbselector.application.usecase.catalog.ResolveTmdbMediaUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class CreateWatchlistSuggestionUseCase {
    public static final int MAX_PENDING_SUGGESTIONS_PER_WATCHLIST = 100;
    public static final int MAX_PENDING_SUGGESTIONS_PER_USER_PER_WATCHLIST = 10;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ResolveTmdbMediaUseCase resolveTmdbMedia;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateWatchlistSuggestionUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ResolveTmdbMediaUseCase resolveTmdbMedia,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.resolveTmdbMedia = resolveTmdbMedia;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistRoomView.SuggestionItemView execute(
            UserId actorId,
            WatchlistId watchlistId,
            MediaId mediaId,
            Long tmdbId,
            MediaType mediaType,
            String rawNote
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        SuggestionNote note = SuggestionNote.ofNullable(rawNote);

        Watchlist preCheck = WatchlistAccess.findViewableOrThrow(
                watchlistRepository,
                friendshipRepository,
                directShareRepository,
                actorId,
                watchlistId
        );
        if (!preCheck.roomsEnabled()) {
            throw new ForbiddenException("This watchlist room is closed");
        }
        if (preCheck.isLiveLinked()) {
            throw new ForbiddenException("Suggestions are disabled on live-linked watchlists");
        }

        MediaId resolvedMediaId = resolveMediaId(actorId, mediaId, tmdbId, mediaType);
        MediaItem media = mediaItemRepository.findById(resolvedMediaId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + resolvedMediaId.value()));

        Instant now = clock.instant();
        WatchlistSuggestion saved = transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                    watchlistRepository,
                    friendshipRepository,
                    directShareRepository,
                    actorId,
                    watchlistId
            );
            if (!watchlist.roomsEnabled()) {
                throw new ForbiddenException("This watchlist room is closed");
            }
            if (watchlist.isLiveLinked()) {
                throw new ForbiddenException("Suggestions are disabled on live-linked watchlists");
            }
            if (watchlist.mediaItemIds().contains(resolvedMediaId)) {
                throw new DuplicateResourceException("This title is already in the watchlist");
            }
            if (roomRepository.existsPendingSuggestion(watchlistId, resolvedMediaId)) {
                throw new DuplicateResourceException("This title is already suggested for this watchlist");
            }
            int listPending = roomRepository.countSuggestionsByWatchlist(watchlistId, SuggestionStatus.PENDING);
            if (listPending >= MAX_PENDING_SUGGESTIONS_PER_WATCHLIST) {
                throw new UnprocessableEntityException(
                        "This room has reached the maximum of " + MAX_PENDING_SUGGESTIONS_PER_WATCHLIST + " pending suggestions"
                );
            }
            int userPending = roomRepository.countPendingSuggestionsByUserAndWatchlist(actorId, watchlistId);
            if (userPending >= MAX_PENDING_SUGGESTIONS_PER_USER_PER_WATCHLIST) {
                throw new UnprocessableEntityException(
                        "You can have at most " + MAX_PENDING_SUGGESTIONS_PER_USER_PER_WATCHLIST + " pending suggestions in a room"
                );
            }
            WatchlistSuggestion suggestion = WatchlistSuggestion.propose(
                    watchlistId,
                    resolvedMediaId,
                    actorId,
                    note,
                    now
            );
            roomRepository.saveSuggestion(suggestion);
            roomRepository.ensureVoteAndUpdateCount(suggestion.id(), actorId, now);
            return suggestion.withVoteCount(1);
        });

        String authorName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "Unknown");
        boolean actorIsAdmin = isAdmin(actorId);
        boolean canEdit = WatchlistAccess.canEdit(preCheck, friendshipRepository, directShareRepository, actorId);
        boolean canModerate = preCheck.official() ? actorIsAdmin : (canEdit || actorIsAdmin);
        return new WatchlistRoomView.SuggestionItemView(
                saved.id(),
                saved.watchlistId(),
                media,
                saved.authorUserId(),
                authorName,
                saved.note() == null ? null : saved.note().value(),
                saved.status(),
                saved.voteCount(),
                true,
                false,
                true,
                canModerate,
                null,
                null,
                saved.createdAt()
        );
    }

    private MediaId resolveMediaId(UserId actorId, MediaId mediaId, Long tmdbId, MediaType mediaType) {
        if (mediaId != null) {
            return mediaId;
        }
        if (tmdbId == null || tmdbId <= 0) {
            throw new IllegalArgumentException("Either mediaId or positive tmdbId must be provided");
        }
        if (resolveTmdbMedia == null) {
            throw new IllegalArgumentException("TMDB media resolution is not available");
        }
        MediaDetailsView details = resolveTmdbMedia.execute(actorId, tmdbId, mediaType, null);
        return details.details().item().id();
    }

    private boolean isAdmin(UserId actorId) {
        Optional<User> user = userRepository.findById(actorId);
        return user.isPresent() && user.get().role() == UserRole.ADMIN;
    }
}
