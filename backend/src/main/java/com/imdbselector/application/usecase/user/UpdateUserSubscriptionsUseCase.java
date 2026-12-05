package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;

import java.util.Objects;
import java.util.Set;

public final class UpdateUserSubscriptionsUseCase {
    private final UserRepository userRepository;

    public UpdateUserSubscriptionsUseCase(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public User execute(UserId userId, Set<UserSubscription> subscriptions) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
        user.replaceSubscriptions(subscriptions);
        return userRepository.save(user);
    }
}
