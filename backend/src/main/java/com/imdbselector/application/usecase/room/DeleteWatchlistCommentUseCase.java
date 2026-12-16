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
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Objects;
import java.util.Optional;

public final class DeleteWatchlistCommentUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistRoomRepository roomRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public DeleteWatchlistCommentUseCase(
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

    public void execute(UserId actorId, WatchlistId watchlistId, WatchlistCommentId commentId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(commentId, "commentId must not be null");

        transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            WatchlistComment comment = roomRepository.findCommentById(commentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId.value()));
            if (!comment.watchlistId().equals(watchlistId)) {
                throw new ResourceNotFoundException("Comment not found in watchlist: " + commentId.value());
            }

            boolean isAdmin = isAdmin(actorId);
            boolean isModerator = watchlist.official() ? isAdmin : (watchlist.isOwnedBy(actorId) || isAdmin);
            if (!comment.isAuthoredBy(actorId) && !isModerator) {
                throw new ForbiddenException("You do not have permission to delete this comment");
            }
            roomRepository.deleteComment(commentId);
        });
    }

    private boolean isAdmin(UserId actorId) {
        Optional<User> user = userRepository.findById(actorId);
        return user.isPresent() && user.get().role() == UserRole.ADMIN;
    }
}
