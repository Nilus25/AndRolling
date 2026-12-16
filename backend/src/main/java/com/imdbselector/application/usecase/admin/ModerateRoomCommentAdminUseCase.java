package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;

import java.util.Objects;

public final class ModerateRoomCommentAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistRoomRepository roomRepository;
    private final TransactionPort transactionPort;

    public ModerateRoomCommentAdminUseCase(
            UserRepository userRepository,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void delete(UserId actorId, WatchlistCommentId commentId) {
        Objects.requireNonNull(commentId, "commentId must not be null");
        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            roomRepository.findCommentById(commentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId.value()));
            roomRepository.deleteComment(commentId);
        });
    }
}
