package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class UpdateUserPreferencesUseCase {
    private final UserRepository userRepository;

    public UpdateUserPreferencesUseCase(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public User execute(UserId userId, QueryFlavor queryFlavor, RegionCode watchRegion, boolean updateWatchRegion) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
        if (queryFlavor != null) {
            user.changeQueryFlavor(queryFlavor);
        }
        if (updateWatchRegion) {
            user.changeWatchRegion(watchRegion);
        }
        return userRepository.save(user);
    }
}
