package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;
import java.util.Set;

public final class UpdateUserSubscriptionsUseCase {
    private final UserRepository userRepository;

    public UpdateUserSubscriptionsUseCase(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public User execute(UserId userId, Set<Integer> providerIds) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
        user.replaceSubscriptionProviderIds(providerIds);
        return userRepository.save(user);
    }
}
