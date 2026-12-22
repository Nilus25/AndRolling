package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;

public final class DeleteUserUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistSubscriptionRepository subscriptionRepository;
    private final ReviewRepository reviewRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final CommunityTagRepository communityTagRepository;
    private final WatchlistLikeRepository likeRepository;
    private final TransactionPort transactionPort;

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, null, null, null, null, null, transactionPort);
    }

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            ReviewRepository reviewRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, reviewRepository, null, null, null, null, transactionPort);
    }

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            ReviewRepository reviewRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, reviewRepository, friendshipRepository, directShareRepository, null, null, transactionPort);
    }

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            ReviewRepository reviewRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort
    ) {
        this(userRepository, watchlistRepository, subscriptionRepository, reviewRepository, friendshipRepository, directShareRepository, roomRepository, null, transactionPort);
    }

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            ReviewRepository reviewRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            CommunityTagRepository communityTagRepository,
            TransactionPort transactionPort
    ) {
        this(
                userRepository,
                watchlistRepository,
                subscriptionRepository,
                reviewRepository,
                friendshipRepository,
                directShareRepository,
                roomRepository,
                communityTagRepository,
                null,
                transactionPort
        );
    }

    public DeleteUserUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            ReviewRepository reviewRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            CommunityTagRepository communityTagRepository,
            WatchlistLikeRepository likeRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.subscriptionRepository = Objects.requireNonNull(subscriptionRepository);
        this.reviewRepository = reviewRepository;
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = roomRepository;
        this.communityTagRepository = communityTagRepository;
        this.likeRepository = likeRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public void execute(UserId userId) {
        transactionPort.inTransaction(() -> {
            userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));

            if (reviewRepository != null) {
                reviewRepository.deleteAllByUserAndAdjustAggregates(userId);
            }
            if (communityTagRepository != null) {
                communityTagRepository.deleteAllVotesByUserAndAdjustScores(userId);
            }
            if (roomRepository != null) {
                roomRepository.deleteAllByUserAndAdjustVoteCounts(userId);
            }
            if (likeRepository != null) {
                likeRepository.deleteAllByUserAndAdjustLikeCounts(userId);
            }
            if (directShareRepository != null) {
                directShareRepository.deleteAllForUser(userId);
            }
            if (friendshipRepository != null) {
                friendshipRepository.deleteAllForUser(userId);
            }
            subscriptionRepository.deleteByUserId(userId);
            List<Watchlist> owned = watchlistRepository.findByOwner(userId);
            for (Watchlist watchlist : owned) {
                if (roomRepository != null) {
                    roomRepository.deleteAllByWatchlistId(watchlist.id());
                }
                if (directShareRepository != null) {
                    directShareRepository.deleteByWatchlistId(watchlist.id());
                }
                if (likeRepository != null) {
                    likeRepository.deleteByWatchlistId(watchlist.id());
                }
                subscriptionRepository.deleteByWatchlistId(watchlist.id());
                watchlistRepository.detachDeletedSourceWatchlist(watchlist.id());
                watchlistRepository.deleteById(watchlist.id());
            }
            userRepository.deleteById(userId);
        });
    }
}
