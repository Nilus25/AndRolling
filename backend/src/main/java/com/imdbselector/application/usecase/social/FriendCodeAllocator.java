package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.FriendCode;

import java.security.SecureRandom;
import java.util.Objects;

public final class FriendCodeAllocator {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ATTEMPTS = 8;

    private FriendCodeAllocator() {
    }

    public static FriendCode generateUnique(UserRepository userRepository) {
        Objects.requireNonNull(userRepository, "userRepository must not be null");
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            FriendCode candidate = FriendCode.generate(RANDOM);
            if (userRepository.findByFriendCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate a unique friend code");
    }
}
