package com.imdbselector.application.usecase.social;

import com.imdbselector.domain.valueobject.FriendCode;

import java.util.List;

public record SocialOverview(
        FriendCode friendCode,
        List<FriendSummary> friends,
        List<PendingFriendRequest> incomingRequests,
        List<PendingFriendRequest> outgoingRequests
) {
    public SocialOverview {
        friends = friends == null ? List.of() : List.copyOf(friends);
        incomingRequests = incomingRequests == null ? List.of() : List.copyOf(incomingRequests);
        outgoingRequests = outgoingRequests == null ? List.of() : List.copyOf(outgoingRequests);
    }
}
