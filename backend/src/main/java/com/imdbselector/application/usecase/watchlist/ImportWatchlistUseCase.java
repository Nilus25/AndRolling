package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.ResolutionResult;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.io.InputStream;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

public final class ImportWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public record ImportResult(Watchlist watchlist, WatchlistImportReport report) {
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, null, transactionPort, Clock.systemUTC());
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, null, transactionPort, clock);
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId ownerId, String name, InputStream csvStream) {
        return executeWithReport(ownerId, name, csvStream).watchlist();
    }

    public ImportResult executeWithReport(UserId ownerId, String name, InputStream csvStream) {
        String trimmed = name == null ? "" : name.trim();
        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            return transactionPort.inTransaction(() -> {
                watchlistRepository.findByOwnerAndName(ownerId, trimmed).ifPresent(existing -> {
                    throw new DuplicateResourceException("You already have a watchlist named: " + trimmed);
                });
                ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                        mediaItemRepository,
                        catalogLookup,
                        csvResult,
                        CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
                );
                List<MediaId> ids = resolution.resolvedItems().stream().map(MediaItem::id).toList();
                Watchlist saved = watchlistRepository.save(Watchlist.create(ownerId, trimmed, ids, clock.instant()));
                return new ImportResult(saved, resolution.report());
            });
        }

        List<MediaItem> parsed = csvParser.parse(csvStream);
        return transactionPort.inTransaction(() -> {
            watchlistRepository.findByOwnerAndName(ownerId, trimmed).ifPresent(existing -> {
                throw new DuplicateResourceException("You already have a watchlist named: " + trimmed);
            });
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            List<MediaId> ids = resolved.stream().map(MediaItem::id).toList();
            Watchlist saved = watchlistRepository.save(Watchlist.create(ownerId, trimmed, ids, clock.instant()));
            return new ImportResult(saved, new WatchlistImportReport(resolved.size(), 0, List.of()));
        });
    }
}
