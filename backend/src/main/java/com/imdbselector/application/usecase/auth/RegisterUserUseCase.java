package com.imdbselector.application.usecase.auth;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.social.FriendCodeAllocator;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;

import java.time.Clock;
import java.util.Objects;

public final class RegisterUserUseCase {
    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenPort tokenPort;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RegisterUserUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TokenPort tokenPort,
            TransactionPort transactionPort
    ) {
        this(userRepository, passwordHasher, tokenPort, transactionPort, Clock.systemUTC());
    }

    public RegisterUserUseCase(
            UserRepository userRepository,
            PasswordHasherPort passwordHasher,
            TokenPort tokenPort,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.tokenPort = Objects.requireNonNull(tokenPort);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public AuthSession execute(String username, String rawPassword) {
        String normalized = CredentialsValidator.normalizeUsername(username);
        CredentialsValidator.validatePassword(rawPassword);
        String hash = passwordHasher.hash(rawPassword);

        User created = transactionPort.inTransaction(() -> {
            userRepository.findByName(normalized).ifPresent(existing -> {
                throw new DuplicateResourceException("Username already taken: " + normalized);
            });
            User user = User.register(normalized, hash, clock.instant());
            FriendCode friendCode = FriendCodeAllocator.generateUnique(userRepository);
            user.changeFriendCode(friendCode);
            return userRepository.save(user);
        });

        String token = tokenPort.issueToken(created.id(), created.name(), created.tokenVersion());
        return new AuthSession(created, token);
    }
}
