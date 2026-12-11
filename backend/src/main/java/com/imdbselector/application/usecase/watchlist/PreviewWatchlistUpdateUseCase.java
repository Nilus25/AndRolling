package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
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

public final class PreviewWatchlistUpdateUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;

    public PreviewWatchlistUpdateUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser
    ) {
        this(watchlistRepository, mediaItemRepository, csvParser, null);
    }

    public PreviewWatchlistUpdateUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
    }

    public WatchlistDiff execute(UserId actorId, WatchlistId watchlistId, InputStream csvStream) {
        Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
        CsvParseResult csvResult = csvParser.parseEntries(csvStream);
        List<MediaItem> incoming = CatalogMediaResolution.resolveEntries(
                mediaItemRepository,
                catalogLookup,
                null,
                csvResult,
                CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP,
                catalogLookup == null
        ).resolvedItems();
        List<MediaItem> current = mediaItemRepository.findByIds(watchlist.mediaItemIds());
        return watchlist.diffAgainst(current, incoming);
    }
}
