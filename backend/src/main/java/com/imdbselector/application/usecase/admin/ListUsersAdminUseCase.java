package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;

public final class ListUsersAdminUseCase {
    private final UserRepository userRepository;

    public ListUsersAdminUseCase(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public List<UserRepository.AdminUserSummary> execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        return userRepository.findAllAdminSummaries();
    }
}
