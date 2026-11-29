package com.imdbselector.application.usecase.auth;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

/**
 * Verifies the caller's current password, updates their BCrypt hash, revokes prior tokens, and issues a fresh session token.
 */
public final class ChangePasswordUseCase {
    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenPort tokenPort;
    private final TransactionPort transactionPort;

    public ChangePasswordUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TokenPort tokenPort,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.tokenPort = Objects.requireNonNull(tokenPort);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public AuthSession execute(UserId userId, String currentPassword, String newPassword) {
        Objects.requireNonNull(userId, "userId must not be null");
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new UnauthorizedException("Current password is incorrect");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));

        if (user.passwordHash() == null || !passwordHasher.matches(currentPassword, user.passwordHash())) {
            throw new UnauthorizedException("Current password is incorrect");
        }

        CredentialsValidator.validatePassword(newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new IllegalArgumentException("New password must be different from current password");
        }

        String updatedHash = passwordHasher.hash(newPassword);
        int updatedVersion = transactionPort.inTransaction(() ->
                userRepository.updatePasswordHashAndIncrementTokenVersion(userId, updatedHash));
        user.changePasswordHash(updatedHash);
        user.incrementTokenVersion();
        String token = tokenPort.issueToken(user.id(), user.name(), updatedVersion);
        return new AuthSession(user, token);
    }
}
