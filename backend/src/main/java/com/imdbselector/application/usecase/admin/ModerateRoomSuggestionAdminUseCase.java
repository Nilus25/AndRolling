package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.util.Objects;

public final class ModerateRoomSuggestionAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistRoomRepository roomRepository;
    private final ResolveWatchlistSuggestionUseCase resolveSuggestion;
    private final TransactionPort transactionPort;

    public ModerateRoomSuggestionAdminUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistRoomRepository roomRepository,
            ResolveWatchlistSuggestionUseCase resolveSuggestion,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.resolveSuggestion = Objects.requireNonNull(resolveSuggestion);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void delete(UserId actorId, WatchlistSuggestionId suggestionId) {
        Objects.requireNonNull(suggestionId, "suggestionId must not be null");
        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            roomRepository.findSuggestionById(suggestionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId.value()));
            roomRepository.deleteSuggestion(suggestionId);
        });
    }

    public ResolveWatchlistSuggestionUseCase.ResolutionResult resolveOfficial(
            UserId actorId,
            WatchlistSuggestionId suggestionId,
            ResolveWatchlistSuggestionUseCase.Action action
    ) {
        Objects.requireNonNull(suggestionId, "suggestionId must not be null");
        Objects.requireNonNull(action, "action must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);
        WatchlistSuggestion suggestion = roomRepository.findSuggestionById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found: " + suggestionId.value()));
        Watchlist watchlist = watchlistRepository.findById(suggestion.watchlistId())
                .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found: " + suggestion.watchlistId().value()));
        if (!watchlist.official()) {
            throw new ForbiddenException("Admins can only accept or dismiss suggestions on official watchlists; use delete for moderation on user watchlists");
        }
        return resolveSuggestion.execute(actorId, watchlist.id(), suggestionId, action, true);
    }
}
