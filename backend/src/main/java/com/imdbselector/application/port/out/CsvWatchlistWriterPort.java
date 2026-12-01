package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;

import java.util.List;

public interface CsvWatchlistWriterPort {
    byte[] write(List<MediaItem> items);
}
