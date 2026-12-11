package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.ResolutionResult;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase.ImportResult;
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
    private final MediaCatalogLookupPort catalogLookup;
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
        this(userRepository, watchlistRepository, mediaItemRepository, csvParser, null, transactionPort, clock);
    }

    public UpdateOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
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
        return executeWithReport(actorId, watchlistId, csvStream, excludeAddedIds, keepRemovedIds).watchlist();
    }

    public ImportResult executeWithReport(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds
    ) {
        Set<MediaId> safeExclude = excludeAddedIds == null ? Set.of() : excludeAddedIds;
        Set<MediaId> safeKeep = keepRemovedIds == null ? Set.of() : keepRemovedIds;

        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            return transactionPort.inTransaction(() -> {
                AdminAuthorization.requireAdmin(userRepository, actorId);
                Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
                ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                        mediaItemRepository,
                        catalogLookup,
                        csvResult,
                        CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
                );
                Watchlist saved = applyUpdate(watchlist, resolution.resolvedItems(), safeExclude, safeKeep);
                return new ImportResult(saved, resolution.report());
            });
        }

        List<MediaItem> parsed = csvParser.parse(csvStream);
        return transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            Watchlist saved = applyUpdate(watchlist, resolved, safeExclude, safeKeep);
            return new ImportResult(saved, new WatchlistImportReport(resolved.size(), 0, List.of()));
        });
    }

    private Watchlist applyUpdate(
            Watchlist watchlist,
            List<MediaItem> resolved,
            Set<MediaId> safeExclude,
            Set<MediaId> safeKeep
    ) {
        Set<MediaId> incomingIds = new LinkedHashSet<>(resolved.stream().map(MediaItem::id).toList());
        Set<MediaId> currentIds = new LinkedHashSet<>(watchlist.mediaItemIds());
        List<MediaId> finalIds = UpdateWatchlistUseCase.mergeIds(
                watchlist.mediaItemIds(), currentIds, incomingIds, safeExclude, safeKeep);
        Instant now = clock.instant();

        watchlist.replaceOfficialItems(finalIds, now);
        return watchlistRepository.save(watchlist);
    }
}
