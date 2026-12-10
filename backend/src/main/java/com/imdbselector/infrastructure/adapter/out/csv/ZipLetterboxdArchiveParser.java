package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.LetterboxdArchiveParserPort;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ZipLetterboxdArchiveParser implements LetterboxdArchiveParserPort {
    private static final Logger log = LoggerFactory.getLogger(ZipLetterboxdArchiveParser.class);
    public static final int DEFAULT_MAX_ENTRIES = 150;
    public static final int DEFAULT_MAX_ENTRY_BYTES = 5 * 1024 * 1024;
    public static final long DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES = 25L * 1024 * 1024;
    public static final int DEFAULT_MAX_ROWS_PER_CSV = 20_000;

    private static final String UTF8_BOM = "\uFEFF";
    private static final Pattern SAFE_LIST_ENTRY = Pattern.compile("^lists/[A-Za-z0-9._-]+\\.csv$");
    private static final Pattern LETTERBOXD_LIST_HEADER = Pattern.compile("^Letterboxd list export.*", Pattern.CASE_INSENSITIVE);

    private final int maxEntries;
    private final int maxEntryBytes;
    private final long maxTotalUncompressedBytes;
    private final int maxRowsPerCsv;

    public ZipLetterboxdArchiveParser() {
        this(
                DEFAULT_MAX_ENTRIES,
                DEFAULT_MAX_ENTRY_BYTES,
                DEFAULT_MAX_TOTAL_UNCOMPRESSED_BYTES,
                DEFAULT_MAX_ROWS_PER_CSV
        );
    }

    public ZipLetterboxdArchiveParser(
            int maxEntries,
            int maxEntryBytes,
            long maxTotalUncompressedBytes,
            int maxRowsPerCsv
    ) {
        this.maxEntries = maxEntries;
        this.maxEntryBytes = maxEntryBytes;
        this.maxTotalUncompressedBytes = maxTotalUncompressedBytes;
        this.maxRowsPerCsv = maxRowsPerCsv;
    }

    @Override
    public LetterboxdArchive parse(InputStream zipStream) {
        if (zipStream == null) {
            throw new InvalidCsvException("Letterboxd ZIP stream must not be null");
        }
        List<LetterboxdFilmEntry> watched = List.of();
        List<LetterboxdRatingEntry> ratings = List.of();
        List<LetterboxdDiaryEntry> diary = List.of();
        List<LetterboxdDiaryEntry> reviews = List.of();
        List<LetterboxdFilmEntry> watchlist = List.of();
        List<LetterboxdListExport> lists = new ArrayList<>();
        List<LetterboxdDiaryEntry> orphanedDiary = List.of();
        List<LetterboxdDiaryEntry> orphanedReviews = List.of();
        List<String> warnings = new ArrayList<>();

        int entryCount = 0;
        long totalUncompressed = 0L;
        boolean recognizedAnySection = false;

        try (ZipInputStream zis = new ZipInputStream(zipStream, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > maxEntries) {
                    throw new InvalidCsvException("Letterboxd archive exceeds maximum entry limit of " + maxEntries);
                }
                String safePath = validateAndNormalizeEntryName(entry.getName());
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                if (!isAllowedArchivePath(safePath)) {
                    drainBounded(zis, totalUncompressed);
                    zis.closeEntry();
                    continue;
                }

                byte[] entryBytes = readBoundedEntryBytes(zis, totalUncompressed);
                totalUncompressed += entryBytes.length;
                zis.closeEntry();

                if (entryBytes.length == 0) {
                    continue;
                }
                if ("watched.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    watched = parseFilmTable(entryBytes, "watched.csv", warnings);
                } else if ("ratings.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    ratings = parseRatings(entryBytes, warnings);
                } else if ("diary.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    diary = parseDiaryOrReviews(entryBytes, false, "diary.csv", warnings);
                } else if ("reviews.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    reviews = parseDiaryOrReviews(entryBytes, true, "reviews.csv", warnings);
                } else if ("watchlist.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    watchlist = parseFilmTable(entryBytes, "watchlist.csv", warnings);
                } else if ("orphaned/diary.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    orphanedDiary = parseDiaryOrReviews(entryBytes, false, "orphaned/diary.csv", warnings);
                } else if ("orphaned/reviews.csv".equals(safePath)) {
                    recognizedAnySection = true;
                    orphanedReviews = parseDiaryOrReviews(entryBytes, true, "orphaned/reviews.csv", warnings);
                } else if (safePath.startsWith("lists/")) {
                    recognizedAnySection = true;
                    parseListExport(safePath, entryBytes, warnings).ifPresent(lists::add);
                }
            }
        } catch (InvalidCsvException ex) {
            throw ex;
        } catch (IOException ex) {
            log.warn("Failed to read Letterboxd ZIP archive", ex);
            throw new InvalidCsvException("Failed to read Letterboxd ZIP archive. Please verify the file is a valid ZIP export.");
        }

        if (!recognizedAnySection) {
            throw new InvalidCsvException("Archive does not look like a Letterboxd export");
        }
        return new LetterboxdArchive(
                watched,
                ratings,
                diary,
                reviews,
                watchlist,
                lists,
                orphanedDiary,
                orphanedReviews,
                warnings
        );
    }

    static String validateAndNormalizeEntryName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new InvalidCsvException("Archive contains an empty entry name");
        }
        if (rawName.indexOf('\0') >= 0 || rawName.contains("\\")) {
            throw new InvalidCsvException("Archive contains unsafe entry path");
        }
        String normalized = rawName.trim();
        if (normalized.startsWith("/")) {
            throw new InvalidCsvException("Archive contains absolute entry path");
        }
        String[] segments = normalized.split("/");
        for (String segment : segments) {
            if ("..".equals(segment) || ".".equals(segment)) {
                throw new InvalidCsvException("Archive contains path traversal entry");
            }
        }
        return normalized;
    }

    private static boolean isAllowedArchivePath(String safePath) {
        return switch (safePath) {
            case "watched.csv",
                    "ratings.csv",
                    "diary.csv",
                    "reviews.csv",
                    "watchlist.csv",
                    "orphaned/diary.csv",
                    "orphaned/reviews.csv" -> true;
            default -> SAFE_LIST_ENTRY.matcher(safePath).matches();
        };
    }

    private void drainBounded(ZipInputStream zis, long currentTotal) throws IOException {
        byte[] buffer = new byte[4096];
        long seen = 0L;
        int read;
        while ((read = zis.read(buffer)) != -1) {
            seen += read;
            if (seen > maxEntryBytes || currentTotal + seen > maxTotalUncompressedBytes) {
                throw new InvalidCsvException("Letterboxd archive exceeds uncompressed size limits");
            }
        }
    }

    private byte[] readBoundedEntryBytes(ZipInputStream zis, long currentTotal) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int entryTotal = 0;
        int read;
        while ((read = zis.read(buffer)) != -1) {
            entryTotal += read;
            if (entryTotal > maxEntryBytes) {
                throw new InvalidCsvException("Archive CSV entry exceeds single-file limit of " + maxEntryBytes + " bytes");
            }
            if (currentTotal + entryTotal > maxTotalUncompressedBytes) {
                throw new InvalidCsvException("Archive exceeds total uncompressed size limit of " + maxTotalUncompressedBytes + " bytes");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private List<LetterboxdFilmEntry> parseFilmTable(byte[] bytes, String sourceName, List<String> warnings) {
        List<Map<String, String>> rows = readTabularRows(bytes, sourceName);
        List<LetterboxdFilmEntry> items = new ArrayList<>(rows.size());
        for (Map<String, String> row : rows) {
            String title = blankToNull(firstPresent(row, "Name", "Title"));
            if (title == null) {
                continue;
            }
            Integer year = parseYear(firstPresent(row, "Year"));
            String uri = blankToNull(firstPresent(row, "Letterboxd URI", "URL"));
            LocalDate date = parseDate(firstPresent(row, "Date"));
            if (year == null && uri == null) {
                warnings.add(sourceName + ": skipped row missing both year and URI for '" + title + "'");
                continue;
            }
            items.add(new LetterboxdFilmEntry(title, year, uri, date));
        }
        return items;
    }

    private List<LetterboxdRatingEntry> parseRatings(byte[] bytes, List<String> warnings) {
        List<Map<String, String>> rows = readTabularRows(bytes, "ratings.csv");
        List<LetterboxdRatingEntry> items = new ArrayList<>(rows.size());
        for (Map<String, String> row : rows) {
            String title = blankToNull(firstPresent(row, "Name", "Title"));
            Rating scaled = parseScaledRating(firstPresent(row, "Rating"));
            if (title == null || scaled == null) {
                continue;
            }
            Integer year = parseYear(firstPresent(row, "Year"));
            String uri = blankToNull(firstPresent(row, "Letterboxd URI", "URL"));
            LocalDate ratedDate = parseDate(firstPresent(row, "Date"));
            if (year == null && uri == null) {
                warnings.add("ratings.csv: skipped row missing both year and URI for '" + title + "'");
                continue;
            }
            items.add(new LetterboxdRatingEntry(title, year, uri, ratedDate, scaled));
        }
        return items;
    }

    private List<LetterboxdDiaryEntry> parseDiaryOrReviews(
            byte[] bytes,
            boolean hasReviewColumn,
            String sourceName,
            List<String> warnings
    ) {
        List<Map<String, String>> rows = readTabularRows(bytes, sourceName);
        List<LetterboxdDiaryEntry> items = new ArrayList<>(rows.size());
        for (Map<String, String> row : rows) {
            String title = blankToNull(firstPresent(row, "Name", "Title"));
            if (title == null) {
                continue;
            }
            Integer year = parseYear(firstPresent(row, "Year"));
            String uri = blankToNull(firstPresent(row, "Letterboxd URI", "URL"));
            Rating scaled = parseScaledRating(firstPresent(row, "Rating"));
            LocalDate watchedDate = parseDate(firstPresent(row, "Watched Date"));
            if (watchedDate == null) {
                watchedDate = parseDate(firstPresent(row, "Date"));
            }
            boolean rewatch = "yes".equalsIgnoreCase(nullToEmpty(firstPresent(row, "Rewatch")));
            String reviewText = hasReviewColumn ? blankToNull(firstPresent(row, "Review")) : null;
            if (year == null && uri == null) {
                warnings.add(sourceName + ": skipped row missing both year and URI for '" + title + "'");
                continue;
            }
            items.add(new LetterboxdDiaryEntry(title, year, uri, watchedDate, scaled, rewatch, reviewText));
        }
        return items;
    }

    private java.util.Optional<LetterboxdListExport> parseListExport(String safePath, byte[] bytes, List<String> warnings) {
        String slug = extractSlug(safePath);
        try (CSVReader reader = new CSVReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            String[] firstRow = reader.readNext();
            if (firstRow == null || firstRow.length == 0) {
                return java.util.Optional.empty();
            }
            String firstCell = stripBom(firstRow[0]);
            String[] headerRow;
            String listName = fallbackListNameFromSlug(slug);
            List<String> tags = List.of();

            if (LETTERBOXD_LIST_HEADER.matcher(firstCell).matches()) {
                String[] metaHeaders = reader.readNext();
                String[] metaValues = reader.readNext();
                if (metaHeaders != null && metaValues != null) {
                    Map<String, String> metaMap = toRowMap(metaHeaders, metaValues);
                    String parsedName = blankToNull(firstPresent(metaMap, "Name"));
                    if (parsedName != null) {
                        listName = parsedName;
                    }
                    tags = parseTagList(firstPresent(metaMap, "Tags"));
                }
                headerRow = findNextNonBlankRow(reader);
            } else {
                headerRow = firstRow;
            }

            if (headerRow == null) {
                return java.util.Optional.empty();
            }

            List<LetterboxdFilmEntry> items = new ArrayList<>();
            int rowCount = 0;
            String[] rowValues;
            while ((rowValues = reader.readNext()) != null) {
                rowCount++;
                if (rowCount > maxRowsPerCsv) {
                    throw new InvalidCsvException(safePath + " exceeds maximum row limit of " + maxRowsPerCsv);
                }
                if (isBlankRow(rowValues)) {
                    continue;
                }
                Map<String, String> row = toRowMap(headerRow, rowValues);
                String title = blankToNull(firstPresent(row, "Name", "Title"));
                if (title == null) {
                    continue;
                }
                Integer year = parseYear(firstPresent(row, "Year"));
                String uri = blankToNull(firstPresent(row, "URL", "Letterboxd URI"));
                if (year == null && uri == null) {
                    warnings.add(safePath + ": skipped item missing both year and URI for '" + title + "'");
                    continue;
                }
                items.add(new LetterboxdFilmEntry(title, year, uri, null));
            }
            return java.util.Optional.of(new LetterboxdListExport(slug, listName, tags, items));
        } catch (IOException | CsvValidationException ex) {
            log.warn("Failed to parse Letterboxd list '{}'", safePath, ex);
            throw new InvalidCsvException("Failed to parse Letterboxd list '" + safePath + "'. Please verify the CSV formatting.");
        }
    }

    private List<Map<String, String>> readTabularRows(byte[] bytes, String sourceName) {
        try (CSVReader reader = new CSVReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            String[] headers = reader.readNext();
            if (headers == null || headers.length == 0) {
                return List.of();
            }
            headers[0] = stripBom(headers[0]);
            List<Map<String, String>> rows = new ArrayList<>();
            String[] values;
            int rowCount = 0;
            while ((values = reader.readNext()) != null) {
                rowCount++;
                if (rowCount > maxRowsPerCsv) {
                    throw new InvalidCsvException(sourceName + " exceeds maximum row limit of " + maxRowsPerCsv);
                }
                if (isBlankRow(values)) {
                    continue;
                }
                rows.add(toRowMap(headers, values));
            }
            return rows;
        } catch (IOException | CsvValidationException ex) {
            log.warn("Failed to parse Letterboxd file '{}'", sourceName, ex);
            throw new InvalidCsvException("Failed to parse Letterboxd file '" + sourceName + "'. Please verify the CSV formatting.");
        }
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
            String header = headers[i] == null ? "" : stripBom(headers[i]).trim();
            if (!header.isEmpty()) {
                map.putIfAbsent(header, values[i]);
            }
        }
        return map;
    }

    private static String firstPresent(Map<String, String> row, String... keys) {
        for (String key : keys) {
            for (Map.Entry<String, String> entry : row.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static Rating parseScaledRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal stars = new BigDecimal(raw.trim());
            if (stars.compareTo(BigDecimal.ZERO) <= 0 || stars.compareTo(BigDecimal.valueOf(5.0)) > 0) {
                return null;
            }
            BigDecimal scaled = stars.multiply(BigDecimal.valueOf(2))
                    .setScale(1, RoundingMode.HALF_UP);
            return Rating.ofOneDecimal(scaled);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Integer parseYear(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return new ReleaseYear(parsed).value();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() >= 10) {
            trimmed = trimmed.substring(0, 10);
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static List<String> parseTagList(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String[] parts = raw.split(",");
        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part == null ? "" : part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return List.copyOf(result);
    }

    private static String extractSlug(String safePath) {
        String name = safePath.substring("lists/".length());
        if (name.endsWith(".csv")) {
            return name.substring(0, name.length() - 4);
        }
        return name;
    }

    private static String fallbackListNameFromSlug(String slug) {
        String cleaned = slug.replace('-', ' ').replace('_', ' ').trim();
        if (cleaned.isEmpty()) {
            return "Letterboxd List";
        }
        return cleaned.substring(0, 1).toUpperCase(Locale.ROOT) + cleaned.substring(1);
    }

    private static String stripBom(String raw) {
        if (raw != null && raw.startsWith(UTF8_BOM)) {
            return raw.substring(1);
        }
        return raw;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
