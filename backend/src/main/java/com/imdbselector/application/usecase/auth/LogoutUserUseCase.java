package com.imdbselector.application.usecase.auth;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class LogoutUserUseCase {
    private final UserRepository userRepository;

    public LogoutUserUseCase(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public void execute(UserId userId) {
        if (userId != null) {
            userRepository.incrementTokenVersion(userId);
        }
    }
}
