package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.util.Objects;

public final class UpdateUserRoleAdminUseCase {
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;

    public UpdateUserRoleAdminUseCase(UserRepository userRepository, TransactionPort transactionPort) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, UserId targetUserId, UserRole newRole) {
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");
        Objects.requireNonNull(newRole, "newRole must not be null");

        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            User target = userRepository.findById(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + targetUserId.value()));

            if (AdminAuthorization.isSystemCurator(target)) {
                throw new ForbiddenException("Cannot change role of the system curator account");
            }
            if (target.role() == newRole) {
                return;
            }
            if (target.isAdmin() && newRole == UserRole.USER && userRepository.countByRole(UserRole.ADMIN) <= 1) {
                throw new IllegalArgumentException("Cannot demote the last remaining admin");
            }

            userRepository.updateRole(targetUserId, newRole);
            if (newRole == UserRole.USER) {
                userRepository.incrementTokenVersion(targetUserId);
            }
        });
    }
}
