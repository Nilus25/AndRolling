package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.admin.AdminAuthorization;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

public final class ResolveWatchlistSuggestionUseCase {
    public enum Action {
        ACCEPT,
        DISMISS,
        REOPEN;

        public static Action fromString(String raw) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("Action must not be blank");
            }
            try {
                return Action.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unknown suggestion action: " + raw, ex);
            }
        }
    }

    public record ResolutionResult(
            WatchlistSuggestion suggestion,
            boolean addedToWatchlist,
            boolean removedFromWatchlist
    ) {
    }

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ResolveWatchlistSuggestionUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistRoomRepository roomRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, null, null, roomRepository, userRepository, transactionPort, clock);
    }

    public ResolveWatchlistSuggestionUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public ResolutionResult execute(
            UserId actorId,
            WatchlistId watchlistId,
            WatchlistSuggestionId suggestionId,
            Action action,
            boolean removeItemOnReopen
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(suggestionId, "suggestionId must not be null");
        Objects.requireNonNull(action, "action must not be null");

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            if (watchlist.official()) {
                AdminAuthorization.requireAdmin(userRepository, actorId);
            } else if (!WatchlistAccess.canEdit(watchlist, friendshipRepository, directShareRepository, actorId)) {
                throw new ForbiddenException("Only the watchlist owner or an editor can moderate suggestions on this watchlist");
            }

            WatchlistSuggestion suggestion = roomRepository.findSuggestionById(suggestionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId.value()));
            if (!suggestion.watchlistId().equals(watchlistId)) {
                throw new ResourceNotFoundException("Suggestion not found in watchlist: " + suggestionId.value());
            }

            Instant now = clock.instant();
            boolean addedToWatchlist = false;
            boolean removedFromWatchlist = false;

            if (action == Action.ACCEPT) {
                if (watchlist.isLiveLinked()) {
                    throw new ForbiddenException("Suggestions cannot be accepted into a live-linked watchlist");
                }
                if (!suggestion.isPending()) {
                    throw new UnprocessableEntityException("Only pending suggestions can be accepted");
                }
                if (watchlist.official()) {
                    addedToWatchlist = watchlistRepository.addOfficialItem(watchlistId, suggestion.mediaId(), now);
                } else {
                    addedToWatchlist = watchlistRepository.addItem(watchlistId, suggestion.mediaId(), now);
                }
                suggestion.accept(actorId, now);
                roomRepository.saveSuggestion(suggestion);
            } else if (action == Action.DISMISS) {
                if (!suggestion.isPending()) {
                    throw new UnprocessableEntityException("Only pending suggestions can be dismissed");
                }
                suggestion.dismiss(actorId, now);
                roomRepository.saveSuggestion(suggestion);
            } else {
                SuggestionStatus previousStatus = suggestion.status();
                if (previousStatus == SuggestionStatus.PENDING) {
                    return new ResolutionResult(suggestion, false, false);
                }
                if (roomRepository.existsPendingSuggestion(watchlistId, suggestion.mediaId())) {
                    throw new DuplicateResourceException("A pending suggestion for this title already exists");
                }
                if (previousStatus == SuggestionStatus.ACCEPTED && removeItemOnReopen) {
                    if (watchlist.official()) {
                        removedFromWatchlist = watchlistRepository.removeOfficialItem(watchlistId, suggestion.mediaId(), now);
                    } else {
                        removedFromWatchlist = watchlistRepository.removeItem(watchlistId, suggestion.mediaId(), now);
                    }
                }
                suggestion.reopen();
                roomRepository.saveSuggestion(suggestion);
            }

            return new ResolutionResult(suggestion, addedToWatchlist, removedFromWatchlist);
        });
    }
}
