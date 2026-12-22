package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.social.DirectShareRecipient;
import com.imdbselector.application.usecase.social.FriendSummary;
import com.imdbselector.application.usecase.social.PendingFriendRequest;
import com.imdbselector.application.usecase.social.SendFriendRequestUseCase;
import com.imdbselector.application.usecase.social.SocialOverview;
import com.imdbselector.application.usecase.social.WatchlistCreatorReview;
import com.imdbselector.domain.valueobject.FriendCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SocialDtos {
    private SocialDtos() {
    }

    public record FriendCodeResponse(String friendCode) {
        public static FriendCodeResponse from(FriendCode code) {
            return new FriendCodeResponse(code.value());
        }
    }

    public record SendFriendRequestPayload(String identifier) {
    }

    public record FriendSummaryResponse(
            UUID userId,
            String username,
            Instant since
    ) {
        public static FriendSummaryResponse from(FriendSummary summary) {
            return new FriendSummaryResponse(summary.userId().value(), summary.username(), summary.since());
        }
    }

    public record PendingFriendRequestResponse(
            UUID userId,
            String username,
            Instant createdAt
    ) {
        public static PendingFriendRequestResponse from(PendingFriendRequest request) {
            return new PendingFriendRequestResponse(request.userId().value(), request.username(), request.createdAt());
        }
    }

    public record SendFriendRequestResponse(
            String status,
            UUID userId,
            String username,
            Instant createdAt,
            Instant respondedAt
    ) {
        public static SendFriendRequestResponse from(SendFriendRequestUseCase.Result result) {
            return new SendFriendRequestResponse(
                    result.status().name(),
                    result.userId().value(),
                    result.username(),
                    result.createdAt(),
                    result.respondedAt()
            );
        }
    }

    public record SocialOverviewResponse(
            String friendCode,
            List<FriendSummaryResponse> friends,
            List<PendingFriendRequestResponse> incomingRequests,
            List<PendingFriendRequestResponse> outgoingRequests
    ) {
        public static SocialOverviewResponse from(SocialOverview overview) {
            return new SocialOverviewResponse(
                    overview.friendCode().value(),
                    overview.friends().stream().map(FriendSummaryResponse::from).toList(),
                    overview.incomingRequests().stream().map(PendingFriendRequestResponse::from).toList(),
                    overview.outgoingRequests().stream().map(PendingFriendRequestResponse::from).toList()
            );
        }
    }

    public record ShareWatchlistWithFriendRequest(String friendUserId, String role) {
        public ShareWatchlistWithFriendRequest(String friendUserId) {
            this(friendUserId, null);
        }
    }

    public record UpdateDirectShareRoleRequest(String role) {
    }

    public record DirectShareRecipientResponse(
            UUID userId,
            String username,
            String role,
            Instant sharedAt
    ) {
        public static DirectShareRecipientResponse from(DirectShareRecipient recipient) {
            return new DirectShareRecipientResponse(
                    recipient.userId().value(),
                    recipient.username(),
                    recipient.role().name(),
                    recipient.sharedAt()
            );
        }
    }

    public record WatchlistCreatorReviewResponse(
            String creatorName,
            BigDecimal rating,
            String reviewText,
            LocalDate watchedAt,
            Instant updatedAt
    ) {
        public static WatchlistCreatorReviewResponse from(WatchlistCreatorReview review) {
            return new WatchlistCreatorReviewResponse(
                    review.creatorName(),
                    review.rating(),
                    review.reviewText(),
                    review.watchedAt(),
                    review.updatedAt()
            );
        }
    }
}
