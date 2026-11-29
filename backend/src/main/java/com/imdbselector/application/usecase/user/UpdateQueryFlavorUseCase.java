package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class UpdateQueryFlavorUseCase {
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public UpdateQueryFlavorUseCase(UserRepository userRepository, TransactionPort transactionPort) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public User execute(UserId userId, QueryFlavor flavor) {
        Objects.requireNonNull(flavor, "flavor must not be null");
        return transactionPort.inTransaction(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
            user.changeQueryFlavor(flavor);
            userRepository.updateQueryFlavor(userId, flavor);
            return user;
        });
    }
}
