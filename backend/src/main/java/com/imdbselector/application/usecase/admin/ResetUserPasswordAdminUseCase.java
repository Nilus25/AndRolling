package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.auth.CredentialsValidator;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class ResetUserPasswordAdminUseCase {
    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TransactionPort transactionPort;

    public ResetUserPasswordAdminUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, UserId targetUserId, String newPassword) {
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");
        CredentialsValidator.validatePassword(newPassword);
        String newHash = passwordHasher.hash(newPassword);

        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            User target = userRepository.findById(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + targetUserId.value()));

            if (AdminAuthorization.isSystemCurator(target)) {
                throw new ForbiddenException("Cannot set a password on the system curator account");
            }

            userRepository.updatePasswordHashAndIncrementTokenVersion(targetUserId, newHash);
        });
    }
}
