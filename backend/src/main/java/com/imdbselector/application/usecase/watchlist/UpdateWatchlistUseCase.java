package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class UpdateWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final CsvWatchlistParserPort csvParser;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public UpdateWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId actorId, WatchlistId watchlistId, InputStream csvStream) {
        return execute(actorId, watchlistId, csvStream, Set.of(), Set.of(), Set.of());
    }

    public Watchlist execute(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds,
            Set<MediaId> markSeenIds
    ) {
        List<MediaItem> parsed = csvParser.parse(csvStream);
        Set<MediaId> safeExclude = excludeAddedIds == null ? Set.of() : excludeAddedIds;
        Set<MediaId> safeKeep = keepRemovedIds == null ? Set.of() : keepRemovedIds;
        Set<MediaId> safeMarkSeen = markSeenIds == null ? Set.of() : markSeenIds;

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            Set<MediaId> incomingIds = new LinkedHashSet<>(resolved.stream().map(MediaItem::id).toList());
            Set<MediaId> currentIds = new LinkedHashSet<>(watchlist.mediaItemIds());

            List<MediaId> finalIds = mergeIds(watchlist.mediaItemIds(), currentIds, incomingIds, safeExclude, safeKeep);
            Instant now = clock.instant();

            watchlist.replaceItems(finalIds, now);
            Watchlist saved = watchlistRepository.save(watchlist);

            if (!safeMarkSeen.isEmpty()) {
                userRepository.findById(actorId)
                        .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
                for (MediaId seenId : safeMarkSeen) {
                    if (incomingIds.contains(seenId) || currentIds.contains(seenId)) {
                        userRepository.addSeenMedia(actorId, seenId, now);
                    }
                }
            }

            return saved;
        });
    }

    public static List<MediaId> mergeIds(
            List<MediaId> currentOrder,
            Set<MediaId> currentIds,
            Set<MediaId> incomingIds,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds
    ) {
        List<MediaId> finalIds = new ArrayList<>();
        for (MediaId existingId : currentOrder) {
            if (incomingIds.contains(existingId) || keepRemovedIds.contains(existingId)) {
                finalIds.add(existingId);
            }
        }
        for (MediaId incomingId : incomingIds) {
            if (!currentIds.contains(incomingId) && !excludeAddedIds.contains(incomingId)) {
                finalIds.add(incomingId);
            }
        }
        return finalIds;
    }
}
