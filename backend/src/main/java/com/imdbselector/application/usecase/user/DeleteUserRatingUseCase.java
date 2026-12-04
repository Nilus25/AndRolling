package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class DeleteUserRatingUseCase {
    private final ReviewRepository reviewRepository;
    private final TransactionPort transactionPort;

    public DeleteUserRatingUseCase(
            ReviewRepository reviewRepository,
            TransactionPort transactionPort
    ) {
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public boolean execute(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        return transactionPort.inTransaction(() ->
                reviewRepository.deleteUserRatingAndAdjustAggregate(userId, mediaId));
    }
}
