package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class BatchAddWatchlistItemsUseCase {
    public static final int MAX_BATCH_SIZE = 10_000;
    private static final int LOOKUP_CHUNK_SIZE = 1_000;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final MediaItemRepository mediaItemRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public BatchAddWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, null, null, mediaItemRepository, transactionPort, clock);
    }

    public BatchAddWatchlistItemsUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            MediaItemRepository mediaItemRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public BatchWatchlistItemsResult execute(
            UserId actorId,
            WatchlistId watchlistId,
            List<MediaId> rawMediaIds
    ) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to modify a watchlist");
        }
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        if (rawMediaIds == null || rawMediaIds.isEmpty()) {
            throw new IllegalArgumentException("mediaIds must not be empty");
        }
        if (rawMediaIds.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<MediaId> distinctIds = List.copyOf(new LinkedHashSet<>(rawMediaIds));
        return transactionPort.inTransaction(() -> {
            WatchlistAccess.findEditableOrThrow(
                    watchlistRepository,
                    friendshipRepository,
                    directShareRepository,
                    actorId,
                    watchlistId
            );
            Set<MediaId> existingMediaIds = loadExistingMediaIds(distinctIds);
            List<MediaId> validIds = distinctIds.stream().filter(existingMediaIds::contains).toList();
            List<MediaId> addedIds = watchlistRepository.addItems(watchlistId, validIds, clock.instant());
            Watchlist updated = WatchlistAccess.findOrThrow(watchlistRepository, watchlistId);
            return new BatchWatchlistItemsResult(watchlistId, addedIds, updated.mediaItemIds().size());
        });
    }

    private Set<MediaId> loadExistingMediaIds(List<MediaId> ids) {
        Set<MediaId> found = new LinkedHashSet<>(ids.size());
        for (int start = 0; start < ids.size(); start += LOOKUP_CHUNK_SIZE) {
            int end = Math.min(start + LOOKUP_CHUNK_SIZE, ids.size());
            List<MediaItem> items = mediaItemRepository.findByIds(ids.subList(start, end));
            for (MediaItem item : items) {
                found.add(item.id());
            }
        }
        return found;
    }
}
