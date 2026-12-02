package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class ClearMediaProgressUseCase {
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public ClearMediaProgressUseCase(UserRepository userRepository, TransactionPort transactionPort) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public User execute(UserId userId, MediaId mediaId) {
        return transactionPort.inTransaction(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
            userRepository.removeInProgressMedia(userId, mediaId);
            user.clearProgress(mediaId);
            return user;
        });
    }
}
