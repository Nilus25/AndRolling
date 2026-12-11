package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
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
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier;
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier.PersonalDataSummary;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

public final class ImportWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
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
        this(watchlistRepository, mediaItemRepository, csvParser, null, null, null, null, transactionPort, Clock.systemUTC());
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, null, null, null, null, transactionPort, clock);
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, catalogLookup, null, null, null, transactionPort, clock);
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
        this(watchlistRepository, mediaItemRepository, csvParser, catalogLookup, null, userRepository, reviewRepository, transactionPort, clock);
    }

    public ImportWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
        this.enrichmentRepository = enrichmentRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId ownerId, String name, InputStream csvStream) {
        return executeWithReport(ownerId, name, csvStream, true, false).watchlist();
    }

    public ImportResult executeWithReport(UserId ownerId, String name, InputStream csvStream) {
        return executeWithReport(ownerId, name, csvStream, true, false);
    }

    public ImportResult executeWithReport(
            UserId ownerId,
            String name,
            InputStream csvStream,
            boolean applyPersonalData
    ) {
        return executeWithReport(ownerId, name, csvStream, applyPersonalData, false);
    }

    public ImportResult executeWithReport(
            UserId ownerId,
            String name,
            InputStream csvStream,
            boolean applyPersonalData,
            boolean overwriteConflicts
    ) {
        String trimmed = name == null ? "" : name.trim();
        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            watchlistRepository.findByOwnerAndName(ownerId, trimmed).ifPresent(existing -> {
                throw new DuplicateResourceException("You already have a watchlist named: " + trimmed);
            });
            ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                    mediaItemRepository,
                    catalogLookup,
                    enrichmentRepository,
                    csvResult,
                    CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
            );
            return transactionPort.inTransaction(() -> {
                watchlistRepository.findByOwnerAndName(ownerId, trimmed).ifPresent(existing -> {
                    throw new DuplicateResourceException("You already have a watchlist named: " + trimmed);
                });
                Instant now = clock.instant();
                LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
                List<MediaId> ids = resolution.resolvedItems().stream().map(MediaItem::id).toList();
                Watchlist saved = watchlistRepository.save(Watchlist.create(ownerId, trimmed, ids, now));
                PersonalDataSummary summary = CsvPersonalDataApplier.apply(
                        userRepository,
                        reviewRepository,
                        ownerId,
                        csvResult.validEntries(),
                        resolution.resolvedItems(),
                        applyPersonalData,
                        overwriteConflicts,
                        false,
                        now,
                        today
                );
                WatchlistImportReport fullReport = resolution.report().withPersonalData(
                        summary.seenAdded(),
                        summary.ratingsAdded() + summary.ratingsUpdated(),
                        summary.reviewsAdded()
                );
                return new ImportResult(saved, fullReport);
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
