package com.imdbselector.application.usecase.social;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class GetSocialOverviewUseCase {
    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;
    private final TransactionPort transactionPort;

    public GetSocialOverviewUseCase(
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.friendshipRepository = Objects.requireNonNull(friendshipRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public SocialOverview execute(UserId actorId) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        FriendCode code = resolveOrAssignFriendCode(actorId);
        List<Friendship> rows = friendshipRepository.findAllForUser(actorId);

        Set<UserId> otherIds = new LinkedHashSet<>();
        for (Friendship friendship : rows) {
            otherIds.add(friendship.otherUser(actorId));
        }
        Map<UserId, String> namesById = otherIds.isEmpty()
                ? Map.of()
                : userRepository.findNamesByIds(otherIds);

        List<FriendSummary> friends = new ArrayList<>();
        List<PendingFriendRequest> incoming = new ArrayList<>();
        List<PendingFriendRequest> outgoing = new ArrayList<>();

        for (Friendship friendship : rows) {
            UserId otherId = friendship.otherUser(actorId);
            String otherName = namesById.getOrDefault(otherId, "Unknown");
            if (friendship.isAccepted()) {
                Instant since = friendship.respondedAt() != null ? friendship.respondedAt() : friendship.createdAt();
                friends.add(new FriendSummary(otherId, otherName, since));
            } else if (friendship.isIncomingFor(actorId)) {
                incoming.add(new PendingFriendRequest(otherId, otherName, friendship.createdAt()));
            } else if (friendship.isOutgoingFrom(actorId)) {
                outgoing.add(new PendingFriendRequest(otherId, otherName, friendship.createdAt()));
            }
        }

        friends.sort(Comparator.comparing(FriendSummary::username, String.CASE_INSENSITIVE_ORDER));
        incoming.sort(Comparator.comparing(PendingFriendRequest::createdAt).reversed());
        outgoing.sort(Comparator.comparing(PendingFriendRequest::createdAt).reversed());

        return new SocialOverview(code, friends, incoming, outgoing);
    }

    private FriendCode resolveOrAssignFriendCode(UserId actorId) {
        User user = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        if (user.friendCode() != null) {
            return user.friendCode();
        }
        return transactionPort.inTransaction(() -> {
            User reloaded = userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
            if (reloaded.friendCode() != null) {
                return reloaded.friendCode();
            }
            FriendCode generated = FriendCodeAllocator.generateUnique(userRepository);
            userRepository.updateFriendCode(actorId, generated);
            return generated;
        });
    }
}
