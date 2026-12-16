package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Clock;
import java.util.Objects;

public final class ToggleSuggestionVoteUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ToggleSuggestionVoteUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistRoomRepository.VoteToggleResult execute(
            UserId actorId,
            WatchlistId watchlistId,
            WatchlistSuggestionId suggestionId
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(suggestionId, "suggestionId must not be null");

        return transactionPort.inTransaction(() -> {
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
            WatchlistSuggestion suggestion = roomRepository.findSuggestionById(suggestionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId.value()));
            if (!suggestion.watchlistId().equals(watchlistId)) {
                throw new ResourceNotFoundException("Suggestion not found in watchlist: " + suggestionId.value());
            }
            if (!suggestion.isPending()) {
                throw new UnprocessableEntityException("Votes can only be toggled on pending suggestions");
            }
            return roomRepository.toggleVoteAndUpdateCount(suggestionId, actorId, clock.instant());
        });
    }
}
