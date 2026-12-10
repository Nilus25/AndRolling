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
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class OpenCsvWatchlistParser implements CsvWatchlistParserPort {
    private static final Logger log = LoggerFactory.getLogger(OpenCsvWatchlistParser.class);
    public static final int MAX_CSV_ROWS = 20_000;
    private static final String UTF8_BOM = "\uFEFF";
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("^tt\\d{5,}$");
    private static final Pattern LETTERBOXD_LIST_HEADER = Pattern.compile("^Letterboxd list export.*", Pattern.CASE_INSENSITIVE);

    @Override
    public CsvParseResult parseEntries(InputStream csvStream) {
        if (csvStream == null) {
            throw new InvalidCsvException("CSV input stream must not be null");
        }
        List<CsvWatchlistEntry> validEntries = new ArrayList<>();
        List<SkippedCsvEntry> skippedEntries = new ArrayList<>();
        String suggestedWatchlistName = null;
        try (CSVReader reader = new CSVReader(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            String[] firstRow = reader.readNext();
            if (firstRow == null || firstRow.length == 0) {
                throw new InvalidCsvException("CSV contained no valid media items");
            }
            firstRow[0] = normalizeHeader(firstRow[0]);
            boolean isLetterboxdListExport = LETTERBOXD_LIST_HEADER.matcher(firstRow[0]).matches();
            String[] headers;
            if (isLetterboxdListExport) {
                String[] metaHeaders = reader.readNext();
                String[] metaValues = reader.readNext();
                if (metaHeaders != null && metaValues != null) {
                    Map<String, String> meta = toRowMap(metaHeaders, metaValues);
                    suggestedWatchlistName = blankToNull(firstPresent(meta, "Name"));
                }
                headers = findNextNonBlankRow(reader);
            } else {
                headers = firstRow;
            }
            if (headers == null || headers.length == 0) {
                throw new InvalidCsvException("CSV contained no valid media items");
            }
            boolean letterboxdFormat = isLetterboxdListExport || isLetterboxdTableHeaders(headers);

            int rowCount = 0;
            String[] values;
            while ((values = reader.readNext()) != null) {
                if (isBlankRow(values)) {
                    continue;
                }
                rowCount++;
                if (rowCount > MAX_CSV_ROWS) {
                    throw new InvalidCsvException("CSV exceeds maximum allowed row count of " + MAX_CSV_ROWS);
                }
                Map<String, String> row = toRowMap(headers, values);
                String rawId = blankToNull(firstPresent(row, "IMDb ID", "Const", "const"));
                String rawTmdbId = blankToNull(firstPresent(row, "TMDB ID", "tmdb_id", "tmdbId"));
                String rawTitle = blankToNull(firstPresent(row, "Title", "title", "Name"));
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

                MediaType resolvedType;
                if (rawType == null && letterboxdFormat) {
                    resolvedType = null;
                } else {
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
                    resolvedType = mediaTypeOpt.get();
                }

                ProgressStatus watchStatus = parseWatchStatus(firstPresent(row, "Watch Status"));
                Rating userRating = parseOneDecimalRating(firstPresent(row, "Your Rating"));
                if (userRating == null && letterboxdFormat) {
                    userRating = parseScaledLetterboxdRating(firstPresent(row, "Rating"));
                }
                LocalDate lastWatchedAt = parseLocalDate(firstPresent(row, "Watched Date", "Last Watched", "Date Rated"));
                String note = isLetterboxdListExport
                        ? null
                        : blankToNull(firstPresent(row, "Review", "Description"));

                validEntries.add(new CsvWatchlistEntry(
                        imdbId,
                        tmdbId,
                        resolvedType,
                        rawTitle,
                        releaseYear,
                        watchStatus,
                        userRating,
                        lastWatchedAt,
                        note
                ));
            }
        } catch (IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse watchlist CSV: " + e.getMessage());
        } catch (IOException | CsvValidationException e) {
            log.warn("Failed to parse watchlist CSV entries", e);
            throw new InvalidCsvException("Failed to parse watchlist CSV. Please verify the CSV formatting.");
        }
        if (validEntries.isEmpty() && skippedEntries.isEmpty()) {
            throw new InvalidCsvException("CSV contained no valid media items");
        }
        return new CsvParseResult(List.copyOf(validEntries), List.copyOf(skippedEntries), suggestedWatchlistName);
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
        } catch (IllegalArgumentException e) {
            throw new InvalidCsvException("Failed to parse watchlist CSV: " + e.getMessage());
        } catch (IOException | CsvValidationException e) {
            log.warn("Failed to parse watchlist CSV", e);
            throw new InvalidCsvException("Failed to parse watchlist CSV. Please verify the CSV formatting.");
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

    private static Rating parseScaledLetterboxdRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal stars = new BigDecimal(raw.trim());
            if (stars.compareTo(BigDecimal.ZERO) <= 0 || stars.compareTo(BigDecimal.valueOf(5.0)) > 0) {
                return null;
            }
            BigDecimal scaled = stars.multiply(BigDecimal.valueOf(2)).setScale(1, RoundingMode.HALF_UP);
            return Rating.ofOneDecimal(scaled);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isLetterboxdTableHeaders(String[] headers) {
        boolean hasName = false;
        boolean hasLetterboxdUri = false;
        boolean hasYear = false;
        boolean hasImdbOrTmdb = false;
        for (String rawHeader : headers) {
            String header = normalizeHeader(rawHeader == null ? "" : rawHeader);
            if ("Name".equalsIgnoreCase(header)) {
                hasName = true;
            } else if ("Letterboxd URI".equalsIgnoreCase(header)) {
                hasLetterboxdUri = true;
            } else if ("Year".equalsIgnoreCase(header)) {
                hasYear = true;
            } else if ("IMDb ID".equalsIgnoreCase(header)
                    || "Const".equalsIgnoreCase(header)
                    || "TMDB ID".equalsIgnoreCase(header)
                    || "Title Type".equalsIgnoreCase(header)) {
                hasImdbOrTmdb = true;
            }
        }
        return hasLetterboxdUri || (hasName && hasYear && !hasImdbOrTmdb);
    }

    private static String[] findNextNonBlankRow(CSVReader reader) throws IOException, CsvValidationException {
        String[] row;
        while ((row = reader.readNext()) != null) {
            if (!isBlankRow(row)) {
                return row;
            }
        }
        return null;
    }

    private static boolean isBlankRow(String[] row) {
        if (row == null || row.length == 0) {
            return true;
        }
        for (String cell : row) {
            if (cell != null && !cell.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, String> toRowMap(String[] headers, String[] values) {
        Map<String, String> map = new LinkedHashMap<>();
        int len = Math.min(headers.length, values.length);
        for (int i = 0; i < len; i++) {
            String key = normalizeHeader(headers[i] == null ? "" : headers[i]);
            if (!key.isEmpty()) {
                map.putIfAbsent(key, values[i]);
            }
        }
        return map;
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
