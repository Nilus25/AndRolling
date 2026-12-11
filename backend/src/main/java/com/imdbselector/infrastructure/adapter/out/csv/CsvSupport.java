package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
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

final class CsvSupport {
    static final int MAX_CSV_ROWS = 20_000;
    static final String UTF8_BOM = "\uFEFF";
    static final Pattern LETTERBOXD_LIST_HEADER =
            Pattern.compile("^Letterboxd list export.*", Pattern.CASE_INSENSITIVE);

    private CsvSupport() {
    }

    static String stripBom(String raw) {
        if (raw != null && raw.startsWith(UTF8_BOM)) {
            return raw.substring(1);
        }
        return raw;
    }

    static String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
        return stripBom(header).trim();
    }

    static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    static boolean isBlankRow(String[] row) {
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

    static String[] findNextNonBlankRow(CSVReader reader) throws IOException, CsvValidationException {
        String[] row;
        while ((row = reader.readNext()) != null) {
            if (!isBlankRow(row)) {
                return row;
            }
        }
        return null;
    }

    static Map<String, String> toRowMap(String[] headers, String[] values) {
        Map<String, String> map = new LinkedHashMap<>();
        int len = Math.min(headers.length, values.length);
        for (int i = 0; i < len; i++) {
            String key = normalizeHeader(headers[i]);
            if (!key.isEmpty()) {
                map.putIfAbsent(key, values[i]);
            }
        }
        return map;
    }

    static String firstPresent(Map<String, String> row, String... keys) {
        for (String key : keys) {
            for (Map.Entry<String, String> entry : row.entrySet()) {
                if (entry.getKey() != null && normalizeHeader(entry.getKey()).equalsIgnoreCase(key)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    static Long parsePositiveLong(String raw) {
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

    static Integer parseNonNegativeInt(String raw) {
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

    static ReleaseYear parseYear(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new ReleaseYear(Integer.parseInt(raw.trim()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static LocalDate parseLocalDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() >= 10) {
            trimmed = trimmed.substring(0, 10);
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static Rating parseRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Rating.of(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static Rating parseOneDecimalRating(String raw) {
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

    static Rating parseScaledLetterboxdRating(String raw) {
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

    static ProgressStatus parseWatchStatus(String raw) {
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

    static Set<Genre> parseGenres(String raw) {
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

    static List<String> parseTagList(String raw) {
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
}
