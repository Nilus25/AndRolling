package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class RegenerateFriendCodeUseCase {
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public RegenerateFriendCodeUseCase(
            UserRepository userRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public FriendCode execute(UserId actorId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        return transactionPort.inTransaction(() -> {
            userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
            FriendCode nextCode = FriendCodeAllocator.generateUnique(userRepository);
            userRepository.updateFriendCode(actorId, nextCode);
            return nextCode;
        });
    }
}
