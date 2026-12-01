package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class UpdateOfficialWatchlistUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public UpdateOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds
    ) {
        List<MediaItem> parsed = csvParser.parse(csvStream);
        Set<MediaId> safeExclude = excludeAddedIds == null ? Set.of() : excludeAddedIds;
        Set<MediaId> safeKeep = keepRemovedIds == null ? Set.of() : keepRemovedIds;

        return transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            Set<MediaId> incomingIds = new LinkedHashSet<>(resolved.stream().map(MediaItem::id).toList());
            Set<MediaId> currentIds = new LinkedHashSet<>(watchlist.mediaItemIds());
            List<MediaId> finalIds = UpdateWatchlistUseCase.mergeIds(
                    watchlist.mediaItemIds(), currentIds, incomingIds, safeExclude, safeKeep);
            Instant now = clock.instant();

            watchlist.replaceItems(finalIds, now);
            return watchlistRepository.save(watchlist);
        });
    }
}
