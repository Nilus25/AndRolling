package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class WatchlistAccess {
    private WatchlistAccess() {
    }

    public static Watchlist findOrThrow(WatchlistRepository repo, WatchlistId watchlistId) {
        return repo.findById(watchlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found: " + watchlistId.value()));
    }

    public static Watchlist findOwnedOrThrow(WatchlistRepository repo, UserId actorId, WatchlistId watchlistId) {
        Watchlist watchlist = findOrThrow(repo, watchlistId);
        if (!watchlist.isOwnedBy(actorId)) {
            throw new ForbiddenException("Only the watchlist owner can modify this watchlist");
        }
        return watchlist;
    }

    public static Watchlist findViewableOrThrow(
            WatchlistRepository repo,
            WatchlistSubscriptionRepository subRepo,
            UserId actorId,
            WatchlistId watchlistId
    ) {
        return findViewableOrThrow(repo, null, null, actorId, watchlistId);
    }

    public static Watchlist findViewableOrThrow(
            WatchlistRepository repo,
            FriendshipRepository friendshipRepo,
            WatchlistDirectShareRepository directShareRepo,
            UserId actorId,
            WatchlistId watchlistId
    ) {
        Watchlist watchlist = findOrThrow(repo, watchlistId);
        boolean isFriend = actorId != null
                && friendshipRepo != null
                && watchlist.ownerUserId() != null
                && friendshipRepo.areFriends(actorId, watchlist.ownerUserId());
        boolean directlyShared = actorId != null
                && directShareRepo != null
                && directShareRepo.isDirectlySharedWith(watchlistId, actorId);
        if (!watchlist.canBeViewedBy(actorId, isFriend, directlyShared)) {
            throw new ForbiddenException("You do not have access to this watchlist");
        }
        return watchlist;
    }

    public static Map<UserId, String> ownerNamesMap(UserRepository userRepository, List<Watchlist> watchlists) {
        Set<UserId> ownerIds = watchlists.stream()
                .map(Watchlist::ownerUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return ownerIds.isEmpty() ? Map.of() : userRepository.findNamesByIds(ownerIds);
    }

    public static Map<UserId, String> ownerNamesMapForProjections(
            UserRepository userRepository,
            List<WatchlistSummaryProjection> projections
    ) {
        Set<UserId> ownerIds = projections.stream()
                .map(WatchlistSummaryProjection::ownerUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return ownerIds.isEmpty() ? Map.of() : userRepository.findNamesByIds(ownerIds);
    }
}
