package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.io.InputStream;
import java.util.List;

public interface CsvWatchlistParserPort {
    enum SkipReason {
        INVALID_IMDB_ID,
        UNSUPPORTED_MEDIA_TYPE
    }

    record CsvWatchlistEntry(ImdbId imdbId, MediaType mediaType, String title) {
    }

    record SkippedCsvEntry(String imdbId, String title, String rawType, SkipReason reason) {
    }

    record CsvParseResult(List<CsvWatchlistEntry> validEntries, List<SkippedCsvEntry> skippedEntries) {
    }

    List<MediaItem> parse(InputStream csvStream);

    default CsvParseResult parseEntries(InputStream csvStream) {
        List<MediaItem> items = parse(csvStream);
        List<CsvWatchlistEntry> entries = items.stream()
                .filter(item -> item.imdbId() != null)
                .map(item -> new CsvWatchlistEntry(item.imdbId(), item.mediaType(), item.title()))
                .toList();
        return new CsvParseResult(entries, List.of());
    }
}
