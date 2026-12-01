package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.io.InputStream;
import java.util.List;
import java.util.Objects;

public final class PreviewOfficialWatchlistUpdateUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;

    public PreviewOfficialWatchlistUpdateUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser
    ) {
        this(userRepository, watchlistRepository, mediaItemRepository, csvParser, null);
    }

    public PreviewOfficialWatchlistUpdateUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
    }

    public WatchlistDiff execute(UserId actorId, WatchlistId watchlistId, InputStream csvStream) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        Watchlist watchlist = AdminAuthorization.requireOfficialWatchlist(watchlistRepository, watchlistId);
        List<MediaItem> incoming;
        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            incoming = CatalogMediaResolution.resolveEntries(
                    mediaItemRepository,
                    catalogLookup,
                    csvResult,
                    CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
            ).resolvedItems();
        } else {
            List<MediaItem> parsed = csvParser.parse(csvStream);
            incoming = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
        }
        List<MediaItem> current = mediaItemRepository.findByIds(watchlist.mediaItemIds());
        return watchlist.diffAgainst(current, incoming);
    }
}
