package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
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
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class ImportWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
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
        this(watchlistRepository, mediaItemRepository, csvParser, null, null, null, transactionPort, Clock.systemUTC());
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, null, null, null, transactionPort, clock);
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, catalogLookup, null, null, transactionPort, clock);
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId ownerId, String name, InputStream csvStream) {
        return executeWithReport(ownerId, name, csvStream, true).watchlist();
    }

    public ImportResult executeWithReport(UserId ownerId, String name, InputStream csvStream) {
        return executeWithReport(ownerId, name, csvStream, true);
    }

    public ImportResult executeWithReport(UserId ownerId, String name, InputStream csvStream, boolean applyPersonalData) {
        String trimmed = name == null ? "" : name.trim();
        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            return transactionPort.inTransaction(() -> {
                watchlistRepository.findByOwnerAndName(ownerId, trimmed).ifPresent(existing -> {
                    throw new DuplicateResourceException("You already have a watchlist named: " + trimmed);
                });
                Instant now = clock.instant();
                ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                        mediaItemRepository,
                        catalogLookup,
                        csvResult,
                        CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
                );
                List<MediaId> ids = resolution.resolvedItems().stream().map(MediaItem::id).toList();
                Watchlist saved = watchlistRepository.save(Watchlist.create(ownerId, trimmed, ids, now));
                CsvPersonalDataApplier.applyIfPresent(
                        userRepository,
                        reviewRepository,
                        ownerId,
                        csvResult.validEntries(),
                        resolution.resolvedItems(),
                        applyPersonalData,
                        now
                );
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
