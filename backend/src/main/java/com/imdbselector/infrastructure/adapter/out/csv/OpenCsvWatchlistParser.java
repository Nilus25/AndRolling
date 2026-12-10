package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
                String rawId = blankToNull(firstPresent(row, "IMDb ID", "Const", "const"));
                String rawTmdbId = blankToNull(firstPresent(row, "TMDB ID", "tmdb_id", "tmdbId"));
                String rawTitle = blankToNull(firstPresent(row, "Title", "title"));
                String rawType = blankToNull(firstPresent(row, "Title Type", "Type"));
                if (rawId == null && rawTmdbId == null && rawTitle == null && rawType == null) {
                    continue;
                }

                ImdbId imdbId = null;
                if (rawId != null) {
                    if (!IMDB_ID_PATTERN.matcher(rawId).matches()) {
                        skippedEntries.add(new SkippedCsvEntry(
                                rawId,
                                rawTitle == null ? "" : rawTitle,
                                rawType == null ? "" : rawType,
                                SkipReason.INVALID_IMDB_ID
                        ));
                        continue;
                    }
                    imdbId = new ImdbId(rawId);
                }

                Long tmdbId = parsePositiveLong(rawTmdbId);
                ReleaseYear year = parseYear(firstPresent(row, "Year"));
                Integer releaseYear = year == null ? null : year.value();
                if (imdbId == null && tmdbId == null && (rawTitle == null || releaseYear == null)) {
                    skippedEntries.add(new SkippedCsvEntry(
                            rawTmdbId == null ? "" : rawTmdbId,
                            rawTitle == null ? "" : rawTitle,
                            rawType == null ? "" : rawType,
                            SkipReason.INVALID_IMDB_ID
                    ));
                    continue;
                }

                Optional<MediaType> mediaTypeOpt = MediaType.tryFromLabel(rawType);
                if (mediaTypeOpt.isEmpty()) {
                    String skippedIdentifier = imdbId != null
                            ? imdbId.value()
                            : (tmdbId != null ? "tmdb:" + tmdbId : "");
                    skippedEntries.add(new SkippedCsvEntry(
                            skippedIdentifier,
                            rawTitle == null ? "" : rawTitle,
                            rawType == null ? "" : rawType,
                            SkipReason.UNSUPPORTED_MEDIA_TYPE
                    ));
                    continue;
                }

                ProgressStatus watchStatus = parseWatchStatus(firstPresent(row, "Watch Status"));
                Rating userRating = parseOneDecimalRating(firstPresent(row, "Your Rating"));
                LocalDate lastWatchedAt = parseLocalDate(firstPresent(row, "Last Watched", "Date Rated"));
                String note = blankToNull(firstPresent(row, "Description"));

                validEntries.add(new CsvWatchlistEntry(
                        imdbId,
                        tmdbId,
                        mediaTypeOpt.get(),
                        rawTitle,
                        releaseYear,
                        watchStatus,
                        userRating,
                        lastWatchedAt,
                        note
                ));
            }
        } catch (IOException | CsvValidationException | IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse watchlist CSV: " + e.getMessage());
        }
        if (validEntries.isEmpty() && skippedEntries.isEmpty()) {
            throw new InvalidCsvException("CSV contained no valid media items");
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
                String rawId = blankToNull(firstPresent(row, "IMDb ID", "Const", "const"));
                String rawTmdbId = blankToNull(firstPresent(row, "TMDB ID", "tmdb_id", "tmdbId"));
                String rawTitle = blankToNull(firstPresent(row, "Title", "title"));
                Long tmdbId = parsePositiveLong(rawTmdbId);
                if ((rawId == null && tmdbId == null) || rawTitle == null) {
                    continue;
                }
                ImdbId imdbId = rawId != null ? new ImdbId(rawId) : null;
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
                        tmdbId,
                        rawTitle,
                        originalTitle,
                        director,
                        year,
                        rating,
                        numVotes,
                        null,
                        null,
                        null,
                        null,
                        runtimeMinutes,
                        mediaTypeOpt.get(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        url,
                        genres,
                        imdbId != null ? MetadataSource.CSV : MetadataSource.TMDB,
                        null
                ));
            }
        } catch (IOException | CsvValidationException | IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse watchlist CSV: " + e.getMessage());
        }
        if (items.isEmpty()) {
            throw new InvalidCsvException("CSV contained no valid media items");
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

    private static Long parsePositiveLong(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ProgressStatus parseWatchStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (ProgressStatus.SEEN.name().equals(normalized)) {
            return ProgressStatus.SEEN;
        }
        if (ProgressStatus.IN_PROGRESS.name().equals(normalized)) {
            return ProgressStatus.IN_PROGRESS;
        }
        return null;
    }

    private static Rating parseOneDecimalRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal decimal = new BigDecimal(raw.trim()).setScale(1, RoundingMode.HALF_UP);
            return Rating.ofOneDecimal(decimal);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static LocalDate parseLocalDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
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
