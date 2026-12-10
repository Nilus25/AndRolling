package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ProgressStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CsvWatchlistWriterPort {
    record CsvExportRow(
            MediaItem item,
            ProgressStatus watchStatus,
            BigDecimal userRating,
            LocalDate lastWatchedAt
    ) {
        public CsvExportRow(MediaItem item) {
            this(item, null, null, null);
        }
    }

    byte[] write(List<MediaItem> items);

    default byte[] writeRows(List<CsvExportRow> rows) {
        return write(rows.stream().map(CsvExportRow::item).toList());
    }
}
