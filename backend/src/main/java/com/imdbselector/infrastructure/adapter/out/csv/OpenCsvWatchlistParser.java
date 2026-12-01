package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class OpenCsvWatchlistParser implements CsvWatchlistParserPort {
    public static final int MAX_CSV_ROWS = 20_000;
    private static final String UTF8_BOM = "\uFEFF";
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("^tt\\d{5,}$");

    @Override
    public CsvParseResult parseEntries(InputStream csvStream) {
        if (csvStream == null) {
            throw new InvalidCsvException("CSV input stream must not be null");
        }
        List<CsvWatchlistEntry> validEntries = new ArrayList<>();
        List<SkippedCsvEntry> skippedEntries = new ArrayList<>();
        try (CSVReaderHeaderAware reader = new CSVReaderHeaderAware(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            int rowCount = 0;
            Map<String, String> row;
            while ((row = reader.readMap()) != null) {
                rowCount++;
                if (rowCount > MAX_CSV_ROWS) {
                    throw new InvalidCsvException("CSV exceeds maximum allowed row count of " + MAX_CSV_ROWS);
                }
                String rawId = blankToNull(firstPresent(row, "Const", "const"));
                String rawTitle = blankToNull(firstPresent(row, "Title", "title"));
                String rawType = blankToNull(firstPresent(row, "Title Type", "Type"));
                if (rawId == null && rawTitle == null && rawType == null) {
                    continue;
                }
                if (rawId == null || !IMDB_ID_PATTERN.matcher(rawId).matches()) {
                    skippedEntries.add(new SkippedCsvEntry(
                            rawId == null ? "" : rawId,
                            rawTitle == null ? "" : rawTitle,
                            rawType == null ? "" : rawType,
                            SkipReason.INVALID_IMDB_ID
                    ));
                    continue;
                }
                Optional<MediaType> mediaTypeOpt = MediaType.tryFromLabel(rawType);
                if (mediaTypeOpt.isEmpty()) {
                    skippedEntries.add(new SkippedCsvEntry(
                            rawId,
                            rawTitle == null ? "" : rawTitle,
                            rawType == null ? "" : rawType,
                            SkipReason.UNSUPPORTED_MEDIA_TYPE
                    ));
                    continue;
                }
                validEntries.add(new CsvWatchlistEntry(new ImdbId(rawId), mediaTypeOpt.get(), rawTitle));
            }
        } catch (IOException | CsvValidationException | IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse IMDB CSV: " + e.getMessage());
        }
        if (validEntries.isEmpty() && skippedEntries.isEmpty()) {
            throw new InvalidCsvException("CSV contained no valid IMDB media items");
        }
        return new CsvParseResult(List.copyOf(validEntries), List.copyOf(skippedEntries));
    }

    @Override
    public List<MediaItem> parse(InputStream csvStream) {
        if (csvStream == null) {
            throw new InvalidCsvException("CSV input stream must not be null");
        }
        List<MediaItem> items = new ArrayList<>();
        try (CSVReaderHeaderAware reader = new CSVReaderHeaderAware(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            int rowCount = 0;
            Map<String, String> row;
            while ((row = reader.readMap()) != null) {
                rowCount++;
                if (rowCount > MAX_CSV_ROWS) {
                    throw new InvalidCsvException("CSV exceeds maximum allowed row count of " + MAX_CSV_ROWS);
                }
                String rawId = firstPresent(row, "Const", "const");
                String rawTitle = firstPresent(row, "Title", "title");
                if (rawId == null || rawId.isBlank() || rawTitle == null || rawTitle.isBlank()) {
                    continue;
                }
                ImdbId imdbId = new ImdbId(rawId);
                Optional<MediaType> mediaTypeOpt = MediaType.tryFromLabel(firstPresent(row, "Title Type", "Type"));
                if (mediaTypeOpt.isEmpty()) {
                    continue;
                }
                String originalTitle = blankToNull(firstPresent(row, "Original Title", "original_title"));
                String director = nullToEmpty(firstPresent(row, "Directors", "Director"));
                ReleaseYear year = parseYear(firstPresent(row, "Year"));
                Rating rating = parseRating(firstPresent(row, "IMDb Rating", "Rating"));
                Integer runtimeMinutes = parseNonNegativeInt(firstPresent(row, "Runtime (mins)", "Runtime"));
                Integer numVotes = parseNonNegativeInt(firstPresent(row, "Num Votes", "Votes"));
                String url = firstPresent(row, "URL", "url");
                Set<Genre> genres = parseGenres(firstPresent(row, "Genres", "Genre"));

                items.add(new MediaItem(
                        MediaId.random(),
                        imdbId,
                        rawTitle,
                        originalTitle,
                        director,
                        year,
                        rating,
                        runtimeMinutes,
                        numVotes,
                        mediaTypeOpt.get(),
                        url,
                        genres,
                        MetadataSource.CSV
                ));
            }
        } catch (IOException | CsvValidationException | IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse IMDB CSV: " + e.getMessage());
        }
        if (items.isEmpty()) {
            throw new InvalidCsvException("CSV contained no valid IMDB media items");
        }
        return items;
    }

    private static String firstPresent(Map<String, String> row, String... keys) {
        for (String key : keys) {
            for (Map.Entry<String, String> entry : row.entrySet()) {
                if (entry.getKey() != null && normalizeHeader(entry.getKey()).equalsIgnoreCase(key)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static String normalizeHeader(String header) {
        String trimmed = header.trim();
        if (trimmed.startsWith(UTF8_BOM)) {
            return trimmed.substring(1).trim();
        }
        return trimmed;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static ReleaseYear parseYear(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new ReleaseYear(Integer.parseInt(raw.trim()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Rating parseRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Rating.of(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Integer parseNonNegativeInt(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed >= 0 ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Set<Genre> parseGenres(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Genre::tryFromLabel)
                .flatMap(Optional::stream)
                .collect(Collectors.toSet());
    }
}
