package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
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
            Set<ImdbId> excludeAddedIds,
            Set<ImdbId> keepRemovedIds
    ) {
        List<MediaItem> parsed = csvParser.parse(csvStream);
        Set<ImdbId> incomingIds = new LinkedHashSet<>(parsed.stream().map(MediaItem::imdbId).toList());
        Set<ImdbId> safeExclude = excludeAddedIds == null ? Set.of() : excludeAddedIds;
        Set<ImdbId> safeKeep = keepRemovedIds == null ? Set.of() : keepRemovedIds;

        return transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
            Set<ImdbId> currentIds = new LinkedHashSet<>(watchlist.mediaItemIds());
            List<ImdbId> finalIds = UpdateWatchlistUseCase.mergeIds(
                    watchlist.mediaItemIds(), currentIds, incomingIds, safeExclude, safeKeep);
            Instant now = clock.instant();

            mediaItemRepository.upsertAll(parsed);
            watchlist.replaceItems(finalIds, now);
            return watchlistRepository.save(watchlist);
        });
    }
}
