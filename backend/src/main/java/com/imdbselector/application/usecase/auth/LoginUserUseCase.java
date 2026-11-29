package com.imdbselector.application.usecase.auth;

import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.User;

import java.util.Objects;
import java.util.Optional;

public final class LoginUserUseCase {
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW";

    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenPort tokenPort;

    public LoginUserUseCase(UserRepository userRepository, PasswordHasherPort passwordHasher, TokenPort tokenPort) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.tokenPort = Objects.requireNonNull(tokenPort);
    }

    public AuthSession execute(String username, String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new UnauthorizedException("Invalid username or password");
        }
        String normalized = normalizeSafely(username);
        if (normalized == null) {
            passwordHasher.matches(rawPassword, DUMMY_BCRYPT_HASH);
            throw new UnauthorizedException("Invalid username or password");
        }

        Optional<User> found = userRepository.findByName(normalized);
        if (found.isEmpty() || found.get().passwordHash() == null) {
            passwordHasher.matches(rawPassword, DUMMY_BCRYPT_HASH);
            throw new UnauthorizedException("Invalid username or password");
        }

        User user = found.get();
        if (!passwordHasher.matches(rawPassword, user.passwordHash())) {
            throw new UnauthorizedException("Invalid username or password");
        }

        String token = tokenPort.issueToken(user.id(), user.name(), user.tokenVersion());
        return new AuthSession(user, token);
    }

    private static String normalizeSafely(String username) {
        try {
            return CredentialsValidator.normalizeUsername(username);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
