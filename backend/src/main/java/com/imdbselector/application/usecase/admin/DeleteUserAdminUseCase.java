package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.util.Objects;

public final class DeleteUserAdminUseCase {
    private final UserRepository userRepository;
    private final DeleteUserUseCase deleteUserUseCase;
    private final TransactionPort transactionPort;

    public DeleteUserAdminUseCase(
            UserRepository userRepository,
            DeleteUserUseCase deleteUserUseCase,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.deleteUserUseCase = Objects.requireNonNull(deleteUserUseCase);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId actorId, UserId targetUserId) {
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");

        transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            if (actorId.equals(targetUserId)) {
                throw new IllegalArgumentException("Admins cannot delete their own account from the admin panel");
            }

            User target = userRepository.findById(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + targetUserId.value()));

            if (AdminAuthorization.isSystemCurator(target)) {
                throw new ForbiddenException("Cannot delete the system curator account");
            }
            if (target.isAdmin() && userRepository.countByRole(UserRole.ADMIN) <= 1) {
                throw new IllegalArgumentException("Cannot delete the last remaining admin");
            }

            deleteUserUseCase.execute(targetUserId);
        });
    }
}
