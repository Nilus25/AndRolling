package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.util.Objects;

public final class MarkMediaSeenUseCase {
    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public MarkMediaSeenUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public User execute(UserId userId, ImdbId imdbId) {
        return transactionPort.inTransaction(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
            mediaItemRepository.findById(imdbId)
                    .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + imdbId.value()));
            userRepository.addSeenMedia(userId, imdbId, clock.instant());
            user.markAsSeen(imdbId);
            return user;
        });
    }
}
