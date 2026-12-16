package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.FriendshipStatus;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class SendFriendRequestUseCase {
    public static final int MAX_FRIENDS = 500;
    public static final int MAX_PENDING_SENT = 50;
    private static final String NOT_FOUND_MESSAGE = "User or friend code not found";

    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public SendFriendRequestUseCase(
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Result execute(UserId actorId, String rawIdentifier) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        if (rawIdentifier == null || rawIdentifier.isBlank()) {
            throw new IllegalArgumentException("Username or friend code is required");
        }
        String trimmed = rawIdentifier.trim();
        return transactionPort.inTransaction(() -> {
            User target = resolveTarget(trimmed)
                    .filter(candidate -> candidate.passwordHash() != null)
                    .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));

            if (target.id().equals(actorId)) {
                throw new IllegalArgumentException("You cannot send a friend request to yourself");
            }

            Instant now = clock.instant();
            Optional<Friendship> existingOpt = friendshipRepository.findBetween(actorId, target.id());
            if (existingOpt.isPresent()) {
                Friendship existing = existingOpt.get();
                if (existing.isAccepted()) {
                    throw new DuplicateResourceException("You are already friends with " + target.name());
                }
                if (existing.isOutgoingFrom(actorId)) {
                    throw new DuplicateResourceException("Friend request already sent to " + target.name());
                }
                enforceFriendCap(actorId, "You have reached the maximum number of friends (" + MAX_FRIENDS + ")");
                enforceFriendCap(target.id(), "This user has reached the maximum number of friends");
                existing.accept(actorId, now);
                Friendship saved = friendshipRepository.save(existing);
                return new Result(
                        saved.status(),
                        target.id(),
                        target.name(),
                        saved.createdAt(),
                        saved.respondedAt()
                );
            }

            enforceFriendCap(actorId, "You have reached the maximum number of friends (" + MAX_FRIENDS + ")");
            if (friendshipRepository.countPendingOutgoingForUser(actorId) >= MAX_PENDING_SENT) {
                throw new UnprocessableEntityException(
                        "You can have at most " + MAX_PENDING_SENT + " pending outgoing friend requests");
            }

            Friendship created = Friendship.request(actorId, target.id(), now);
            Friendship saved = friendshipRepository.save(created);
            return new Result(
                    saved.status(),
                    target.id(),
                    target.name(),
                    saved.createdAt(),
                    saved.respondedAt()
            );
        });
    }

    private Optional<User> resolveTarget(String trimmed) {
        Optional<User> byCode = FriendCode.tryParse(trimmed)
                .flatMap(userRepository::findByFriendCode);
        if (byCode.isPresent()) {
            return byCode;
        }
        return userRepository.findByNameIgnoreCase(trimmed);
    }

    private void enforceFriendCap(UserId userId, String message) {
        if (friendshipRepository.countAcceptedForUser(userId) >= MAX_FRIENDS) {
            throw new UnprocessableEntityException(message);
        }
    }

    public record Result(
            FriendshipStatus status,
            UserId userId,
            String username,
            Instant createdAt,
            Instant respondedAt
    ) {
    }
}
