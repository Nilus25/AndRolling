package com.imdbselector.application.usecase.room;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.watchlist.WatchlistAccess;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class CreateWatchlistCommentUseCase {
    public static final int MAX_COMMENTS_PER_WATCHLIST = 500;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistRoomRepository roomRepository;
    private final UserRepository userRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateWatchlistCommentUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            UserRepository userRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.roomRepository = Objects.requireNonNull(roomRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistRoomView.CommentItemView execute(UserId actorId, WatchlistId watchlistId, String rawBody) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        RoomCommentBody body = new RoomCommentBody(rawBody);

        Instant now = clock.instant();
        Watchlist[] resolvedWatchlist = new Watchlist[1];
        WatchlistComment saved = transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findViewableOrThrow(
                    watchlistRepository,
                    friendshipRepository,
                    directShareRepository,
                    actorId,
                    watchlistId
            );
            if (!watchlist.roomsEnabled()) {
                throw new ForbiddenException("This watchlist room is closed");
            }
            int currentCount = roomRepository.countCommentsByWatchlist(watchlistId);
            if (currentCount >= MAX_COMMENTS_PER_WATCHLIST) {
                throw new UnprocessableEntityException(
                        "This room has reached the maximum of " + MAX_COMMENTS_PER_WATCHLIST + " comments"
                );
            }
            resolvedWatchlist[0] = watchlist;
            WatchlistComment comment = WatchlistComment.create(watchlistId, actorId, body, now);
            return roomRepository.saveComment(comment);
        });

        String authorName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "Unknown");
        Optional<User> actorOpt = userRepository.findById(actorId);
        boolean authorIsAdmin = actorOpt.isPresent() && actorOpt.get().role() == UserRole.ADMIN;
        boolean authorIsOwner = resolvedWatchlist[0].isOwnedBy(actorId);

        return new WatchlistRoomView.CommentItemView(
                saved.id(),
                saved.watchlistId(),
                saved.authorUserId(),
                authorName,
                authorIsOwner,
                authorIsAdmin,
                saved.body().value(),
                saved.isEdited(),
                true,
                true,
                saved.createdAt(),
                saved.updatedAt()
        );
    }
}
