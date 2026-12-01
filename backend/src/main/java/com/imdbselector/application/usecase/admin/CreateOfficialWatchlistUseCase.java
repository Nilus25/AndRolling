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
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

public final class CreateOfficialWatchlistUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateOfficialWatchlistUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(userRepository, watchlistRepository, mediaItemRepository, csvParser, null, transactionPort, clock);
    }

    public CreateOfficialWatchlistUseCase(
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

    public Watchlist execute(UserId actorId, String name, InputStream csvStream) {
        return executeWithReport(actorId, name, csvStream).watchlist();
    }

    public ImportResult executeWithReport(UserId actorId, String name, InputStream csvStream) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Watchlist name must not be blank");
        }
        String normalizedName = name.trim();
        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            return transactionPort.inTransaction(() -> {
                AdminAuthorization.requireAdmin(userRepository, actorId);
                Instant now = clock.instant();
                User curator = AdminAuthorization.findOrCreateCurator(userRepository, now);
                if (watchlistRepository.findByOwnerAndName(curator.id(), normalizedName).isPresent()) {
                    throw new DuplicateResourceException("Official watchlist already exists: " + normalizedName);
                }
                ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                        mediaItemRepository,
                        catalogLookup,
                        csvResult,
                        CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
                );
                List<MediaId> orderedIds = new ArrayList<>(
                        new LinkedHashSet<>(resolution.resolvedItems().stream().map(MediaItem::id).toList()));
                Watchlist official = Watchlist.createOfficial(curator.id(), normalizedName, orderedIds, now);
                return new ImportResult(watchlistRepository.save(official), resolution.report());
            });
        }

        List<MediaItem> parsed = csvParser.parse(csvStream);
        return transactionPort.inTransaction(() -> {
            AdminAuthorization.requireAdmin(userRepository, actorId);
            Instant now = clock.instant();
            User curator = AdminAuthorization.findOrCreateCurator(userRepository, now);
            if (watchlistRepository.findByOwnerAndName(curator.id(), normalizedName).isPresent()) {
                throw new DuplicateResourceException("Official watchlist already exists: " + normalizedName);
            }
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            List<MediaId> orderedIds = new ArrayList<>(new LinkedHashSet<>(resolved.stream().map(MediaItem::id).toList()));
            Watchlist official = Watchlist.createOfficial(curator.id(), normalizedName, orderedIds, now);
            return new ImportResult(
                    watchlistRepository.save(official),
                    new WatchlistImportReport(resolved.size(), 0, List.of())
            );
        });
    }
}
