package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistWriterPort;
import com.imdbselector.application.port.out.CsvWatchlistWriterPort.CsvExportRow;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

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
        return execute(actorId, new WatchlistTarget.Persisted(watchlistId), criteria, sortBy, sortDirection);
    }

    public WatchlistCsvExport execute(
            UserId actorId,
            WatchlistTarget target,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        List<WatchlistItemView> views = getWatchlistItems.execute(actorId, target, criteria, sortBy, sortDirection);
        List<CsvExportRow> rows = views.stream()
                .map(view -> new CsvExportRow(
                        view.item(),
                        resolveStatus(view),
                        view.userRating(),
                        view.lastWatchedAt()
                ))
                .toList();
        byte[] bytes = csvWriter.writeRows(rows);
        return new WatchlistCsvExport(UUID.randomUUID() + ".csv", bytes);
    }

    private static ProgressStatus resolveStatus(WatchlistItemView view) {
        if (view.seen()) {
            return ProgressStatus.SEEN;
        }
        if (view.inProgress()) {
            return ProgressStatus.IN_PROGRESS;
        }
        return null;
    }
}
