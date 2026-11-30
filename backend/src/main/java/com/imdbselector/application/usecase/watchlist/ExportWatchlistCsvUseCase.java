package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistWriterPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Exports a filtered and sorted viewable watchlist as an IMDb-compatible CSV file.
 */
public final class ExportWatchlistCsvUseCase {
    private final GetWatchlistItemsUseCase getWatchlistItems;
    private final CsvWatchlistWriterPort csvWriter;

    public ExportWatchlistCsvUseCase(
            GetWatchlistItemsUseCase getWatchlistItems,
            CsvWatchlistWriterPort csvWriter
    ) {
        this.getWatchlistItems = Objects.requireNonNull(getWatchlistItems, "getWatchlistItems must not be null");
        this.csvWriter = Objects.requireNonNull(csvWriter, "csvWriter must not be null");
    }

    public WatchlistCsvExport execute(
            UserId actorId,
            WatchlistId watchlistId,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        List<WatchlistItemView> views = getWatchlistItems.execute(actorId, watchlistId, criteria, sortBy, sortDirection);
        List<MediaItem> items = views.stream()
                .map(WatchlistItemView::item)
                .toList();
        byte[] bytes = csvWriter.write(items);
        return new WatchlistCsvExport(UUID.randomUUID() + ".csv", bytes);
    }
}
