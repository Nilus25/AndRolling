package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

public interface CsvWatchlistParserPort {
    enum SkipReason {
        INVALID_IMDB_ID,
        UNSUPPORTED_MEDIA_TYPE
    }

    record CsvWatchlistEntry(
            ImdbId imdbId,
            Long tmdbId,
            MediaType mediaType,
            String title,
            Integer releaseYear,
            ProgressStatus watchStatus,
            Rating userRating,
            LocalDate lastWatchedAt,
            String note
    ) {
        public CsvWatchlistEntry(ImdbId imdbId, MediaType mediaType, String title) {
            this(imdbId, null, mediaType, title, null, null, null, null, null);
        }

        public CsvWatchlistEntry(ImdbId imdbId, Long tmdbId, MediaType mediaType, String title) {
            this(imdbId, tmdbId, mediaType, title, null, null, null, null, null);
        }

        public CsvWatchlistEntry(
                ImdbId imdbId,
                Long tmdbId,
                MediaType mediaType,
                String title,
                ProgressStatus watchStatus,
                Rating userRating,
                LocalDate lastWatchedAt
        ) {
            this(imdbId, tmdbId, mediaType, title, null, watchStatus, userRating, lastWatchedAt, null);
        }
    }

    record SkippedCsvEntry(String imdbId, String title, String rawType, SkipReason reason) {
    }

    record CsvParseResult(
            List<CsvWatchlistEntry> validEntries,
            List<SkippedCsvEntry> skippedEntries,
            String suggestedWatchlistName
    ) {
        public CsvParseResult(List<CsvWatchlistEntry> validEntries, List<SkippedCsvEntry> skippedEntries) {
            this(validEntries, skippedEntries, null);
        }
    }

    List<MediaItem> parse(InputStream csvStream);

    default CsvParseResult parseEntries(InputStream csvStream) {
        List<MediaItem> items = parse(csvStream);
        List<CsvWatchlistEntry> entries = items.stream()
                .filter(item -> item.imdbId() != null || item.tmdbId() != null)
                .map(item -> new CsvWatchlistEntry(
                        item.imdbId(),
                        item.tmdbId(),
                        item.mediaType(),
                        item.title(),
                        item.releaseYear() == null ? null : item.releaseYear().value(),
                        null,
                        null,
                        null,
                        null
                ))
                .toList();
        return new CsvParseResult(entries, List.of());
    }
}
