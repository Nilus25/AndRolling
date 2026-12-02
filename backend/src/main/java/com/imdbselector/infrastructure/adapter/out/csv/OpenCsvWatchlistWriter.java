package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistWriterPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.opencsv.CSVWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public final class OpenCsvWatchlistWriter implements CsvWatchlistWriterPort {
    private static final String[] HEADERS = {
            "Position",
            "Const",
            "Created",
            "Modified",
            "Description",
            "Title",
            "Original Title",
            "URL",
            "Title Type",
            "IMDb Rating",
            "Runtime (mins)",
            "Year",
            "Genres",
            "Num Votes",
            "Release Date",
            "Directors",
            "Your Rating",
            "Date Rated"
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
        String exportDate = LocalDate.now(clock).toString();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (CSVWriter writer = new CSVWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
            writer.writeNext(HEADERS, false);
            for (int i = 0; i < items.size(); i++) {
                MediaItem item = Objects.requireNonNull(items.get(i), "media item must not be null");
                writer.writeNext(toRow(i, item, exportDate, scoreSourcePreference), false);
            }
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write IMDb watchlist CSV", e);
        }
        return output.toByteArray();
    }

    private static String[] toRow(
            int index,
            MediaItem item,
            String exportDate,
            ScoreSourcePreference scoreSourcePreference
    ) {
        String imdbId = item.imdbId() != null ? item.imdbId().value() : "";
        String imdbUrl = item.imdbUrl() != null ? item.imdbUrl() : "";
        String originalTitle = item.originalTitle() != null ? item.originalTitle() : item.title();
        Rating effectiveRating = item.rating(scoreSourcePreference);
        String rating = effectiveRating != null ? effectiveRating.value().toPlainString() : "";
        String runtime = item.runtimeMinutes() != null ? String.valueOf(item.runtimeMinutes()) : "";
        String year = item.releaseYear() != null ? String.valueOf(item.releaseYear().value()) : "";
        String genres = item.genres().stream()
                .map(Genre::label)
                .sorted()
                .collect(Collectors.joining(", "));
        Integer effectiveVotes = item.numVotes(scoreSourcePreference);
        String numVotes = effectiveVotes != null ? String.valueOf(effectiveVotes) : "";

        return new String[] {
                String.valueOf(index + 1),
                imdbId,
                exportDate,
                exportDate,
                "",
                sanitizeCsvCell(item.title()),
                sanitizeCsvCell(originalTitle),
                imdbUrl,
                item.mediaType().label(),
                rating,
                runtime,
                year,
                genres,
                numVotes,
                "",
                sanitizeCsvCell(item.director()),
                "",
                ""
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
