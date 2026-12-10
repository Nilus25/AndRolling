package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistWriterPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.opencsv.CSVWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

public final class OpenCsvWatchlistWriter implements CsvWatchlistWriterPort {
    private static final String[] HEADERS = {
            "IMDb ID",
            "TMDB ID",
            "Title Type",
            "Title",
            "Year",
            "Watch Status",
            "Your Rating",
            "Last Watched"
    };

    private final Clock clock;
    private final ScoreSourcePreference scoreSourcePreference;

    public OpenCsvWatchlistWriter(Clock clock) {
        this(clock, ScoreSourcePreference.OMDB);
    }

    public OpenCsvWatchlistWriter(Clock clock, ScoreSourcePreference scoreSourcePreference) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.scoreSourcePreference = Objects.requireNonNull(
                scoreSourcePreference, "scoreSourcePreference must not be null");
    }

    public OpenCsvWatchlistWriter() {
        this(Clock.systemUTC(), ScoreSourcePreference.OMDB);
    }

    @Override
    public byte[] write(List<MediaItem> items) {
        Objects.requireNonNull(items, "items must not be null");
        List<CsvExportRow> rows = items.stream()
                .map(CsvExportRow::new)
                .toList();
        return writeRows(rows);
    }

    @Override
    public byte[] writeRows(List<CsvExportRow> rows) {
        Objects.requireNonNull(rows, "rows must not be null");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (CSVWriter writer = new CSVWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
            writer.writeNext(HEADERS, false);
            for (CsvExportRow row : rows) {
                Objects.requireNonNull(row, "row must not be null");
                Objects.requireNonNull(row.item(), "media item must not be null");
                writer.writeNext(toRow(row), false);
            }
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write AndRolling watchlist CSV", e);
        }
        return output.toByteArray();
    }

    public Clock clock() {
        return clock;
    }

    public ScoreSourcePreference scoreSourcePreference() {
        return scoreSourcePreference;
    }

    private static String[] toRow(CsvExportRow row) {
        MediaItem item = row.item();
        String imdbId = item.imdbId() != null ? item.imdbId().value() : "";
        String tmdbId = item.tmdbId() != null ? String.valueOf(item.tmdbId()) : "";
        String mediaType = item.mediaType() != null ? item.mediaType().label() : "";
        String year = item.releaseYear() != null ? String.valueOf(item.releaseYear().value()) : "";
        ProgressStatus status = row.watchStatus();
        String watchStatus = status == null ? "" : status.name();
        String userRating = row.userRating() == null
                ? ""
                : row.userRating().setScale(1, RoundingMode.HALF_UP).toPlainString();
        String lastWatched = row.lastWatchedAt() == null ? "" : row.lastWatchedAt().toString();

        return new String[] {
                imdbId,
                tmdbId,
                mediaType,
                sanitizeCsvCell(item.title()),
                year,
                watchStatus,
                userRating,
                lastWatched
        };
    }

    static String sanitizeCsvCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }
}
