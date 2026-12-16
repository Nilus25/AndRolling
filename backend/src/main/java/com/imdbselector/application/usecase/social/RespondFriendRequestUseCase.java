package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class RespondFriendRequestUseCase {
    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public RespondFriendRequestUseCase(
            FriendshipRepository friendshipRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public FriendSummary accept(UserId actorId, UserId requesterUserId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(requesterUserId, "requesterUserId must not be null");
        return transactionPort.inTransaction(() -> {
            Friendship friendship = friendshipRepository.findBetween(actorId, requesterUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Friend request not found"));
            if (!friendship.isIncomingFor(actorId)) {
                throw new ForbiddenException("Only the recipient of a pending friend request can accept it");
            }
            if (friendshipRepository.countAcceptedForUser(actorId) >= SendFriendRequestUseCase.MAX_FRIENDS) {
                throw new UnprocessableEntityException(
                        "You have reached the maximum number of friends (" + SendFriendRequestUseCase.MAX_FRIENDS + ")");
            }
            if (friendshipRepository.countAcceptedForUser(requesterUserId) >= SendFriendRequestUseCase.MAX_FRIENDS) {
                throw new UnprocessableEntityException("This user has reached the maximum number of friends");
            }
            Instant now = clock.instant();
            friendship.accept(actorId, now);
            Friendship saved = friendshipRepository.save(friendship);
            Map<UserId, String> names = userRepository.findNamesByIds(Set.of(requesterUserId));
            String username = names.getOrDefault(requesterUserId, "Unknown");
            return new FriendSummary(requesterUserId, username, saved.respondedAt());
        });
    }

    public void decline(UserId actorId, UserId requesterUserId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(requesterUserId, "requesterUserId must not be null");
        transactionPort.inTransaction(() -> {
            Friendship friendship = friendshipRepository.findBetween(actorId, requesterUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Friend request not found"));
            if (!friendship.isIncomingFor(actorId)) {
                throw new ForbiddenException("Only the recipient of a pending friend request can decline it");
            }
            friendshipRepository.deleteBetween(actorId, requesterUserId);
        });
    }
}
