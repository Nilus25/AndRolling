package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;

import java.util.List;

/**
 * Outbound port for serializing watchlist media items into an IMDb-compatible CSV payload.
 */
public interface CsvWatchlistWriterPort {
    byte[] write(List<MediaItem> items);
}
