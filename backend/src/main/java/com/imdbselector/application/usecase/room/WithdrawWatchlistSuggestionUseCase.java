package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.util.Objects;
import java.util.Optional;

public final class WithdrawWatchlistSuggestionUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistRoomRepository roomRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public WithdrawWatchlistSuggestionUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistRoomRepository roomRepository,
            UserRepository userRepository,
            TransactionPort transactionPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, WatchlistId watchlistId, WatchlistSuggestionId suggestionId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(suggestionId, "suggestionId must not be null");

        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            WatchlistSuggestion suggestion = roomRepository.findSuggestionById(suggestionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId.value()));
            if (!suggestion.watchlistId().equals(watchlistId)) {
                throw new ResourceNotFoundException("Suggestion not found in watchlist: " + suggestionId.value());
            }

            boolean isAdmin = isAdmin(actorId);
            boolean isModerator = watchlist.official() ? isAdmin : (watchlist.isOwnedBy(actorId) || isAdmin);
            boolean canWithdrawAsAuthor = suggestion.isAuthoredBy(actorId) && suggestion.isPending();
            if (!isModerator && !canWithdrawAsAuthor) {
                throw new ForbiddenException("You do not have permission to delete this suggestion");
            }
            roomRepository.deleteSuggestion(suggestionId);
        });
    }

    private boolean isAdmin(UserId actorId) {
        Optional<User> user = userRepository.findById(actorId);
        return user.isPresent() && user.get().role() == UserRole.ADMIN;
    }
}
