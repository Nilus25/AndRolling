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
import com.opencsv.exceptions.CsvValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

public final class OpenCsvWatchlistParser implements CsvWatchlistParserPort {
    private static final Logger log = LoggerFactory.getLogger(OpenCsvWatchlistParser.class);
    public static final int MAX_CSV_ROWS = CsvSupport.MAX_CSV_ROWS;
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("^tt\\d{5,}$");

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
            firstRow[0] = CsvSupport.normalizeHeader(firstRow[0]);
            boolean isLetterboxdListExport = CsvSupport.LETTERBOXD_LIST_HEADER.matcher(firstRow[0]).matches();
            String[] headers;
            if (isLetterboxdListExport) {
                String[] metaHeaders = reader.readNext();
                String[] metaValues = reader.readNext();
                if (metaHeaders != null && metaValues != null) {
                    Map<String, String> meta = CsvSupport.toRowMap(metaHeaders, metaValues);
                    suggestedWatchlistName = CsvSupport.blankToNull(CsvSupport.firstPresent(meta, "Name"));
                }
                headers = CsvSupport.findNextNonBlankRow(reader);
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
                if (CsvSupport.isBlankRow(values)) {
                    continue;
                }
                rowCount++;
                if (rowCount > MAX_CSV_ROWS) {
                    throw new InvalidCsvException("CSV exceeds maximum allowed row count of " + MAX_CSV_ROWS);
                }
                Map<String, String> row = CsvSupport.toRowMap(headers, values);
                String rawId = CsvSupport.blankToNull(CsvSupport.firstPresent(row, "IMDb ID", "Const", "const"));
                String rawTmdbId = CsvSupport.blankToNull(CsvSupport.firstPresent(row, "TMDB ID", "tmdb_id", "tmdbId"));
                String rawTitle = CsvSupport.blankToNull(CsvSupport.firstPresent(row, "Title", "title", "Name"));
                String rawType = CsvSupport.blankToNull(CsvSupport.firstPresent(row, "Title Type", "Type"));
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

                Long tmdbId = CsvSupport.parsePositiveLong(rawTmdbId);
                ReleaseYear year = CsvSupport.parseYear(CsvSupport.firstPresent(row, "Year"));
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

                ProgressStatus watchStatus = CsvSupport.parseWatchStatus(CsvSupport.firstPresent(row, "Watch Status"));
                Rating userRating = CsvSupport.parseOneDecimalRating(CsvSupport.firstPresent(row, "Your Rating"));
                if (userRating == null && letterboxdFormat) {
                    userRating = CsvSupport.parseScaledLetterboxdRating(CsvSupport.firstPresent(row, "Rating"));
                }
                LocalDate lastWatchedAt = CsvSupport.parseLocalDate(
                        CsvSupport.firstPresent(row, "Watched Date", "Last Watched", "Date Rated"));
                String note = isLetterboxdListExport
                        ? null
                        : CsvSupport.blankToNull(CsvSupport.firstPresent(row, "Review", "Description"));
                MediaItem seedItem = (!letterboxdFormat && (imdbId != null || tmdbId != null)
                        && rawTitle != null && resolvedType != null)
                        ? buildSeedItem(row, imdbId, tmdbId, rawTitle, resolvedType, year)
                        : null;

                validEntries.add(new CsvWatchlistEntry(
                        imdbId,
                        tmdbId,
                        resolvedType,
                        rawTitle,
                        releaseYear,
                        watchStatus,
                        userRating,
                        lastWatchedAt,
                        note,
                        seedItem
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

    private static MediaItem buildSeedItem(
            Map<String, String> row,
            ImdbId imdbId,
            Long tmdbId,
            String title,
            MediaType mediaType,
            ReleaseYear year
    ) {
        String originalTitle = CsvSupport.blankToNull(CsvSupport.firstPresent(row, "Original Title", "original_title"));
        String director = CsvSupport.nullToEmpty(CsvSupport.firstPresent(row, "Directors", "Director"));
        Rating rating = CsvSupport.parseRating(CsvSupport.firstPresent(row, "IMDb Rating", "Rating"));
        Integer runtimeMinutes = CsvSupport.parseNonNegativeInt(CsvSupport.firstPresent(row, "Runtime (mins)", "Runtime"));
        Integer numVotes = CsvSupport.parseNonNegativeInt(CsvSupport.firstPresent(row, "Num Votes", "Votes"));
        String url = CsvSupport.firstPresent(row, "URL", "url");
        Set<Genre> genres = CsvSupport.parseGenres(CsvSupport.firstPresent(row, "Genres", "Genre"));

        return MediaItem.builder(MediaId.random(), title, mediaType)
                .imdbId(imdbId)
                .tmdbId(tmdbId)
                .originalTitle(originalTitle)
                .director(director)
                .releaseYear(year)
                .imdbRating(rating)
                .imdbVotes(numVotes)
                .runtimeMinutes(runtimeMinutes)
                .imdbUrl(url)
                .genres(genres)
                .source(imdbId != null ? MetadataSource.CSV : MetadataSource.TMDB)
                .build();
    }

    private static boolean isLetterboxdTableHeaders(String[] headers) {
        boolean hasName = false;
        boolean hasLetterboxdUri = false;
        boolean hasYear = false;
        boolean hasImdbOrTmdb = false;
        for (String rawHeader : headers) {
            String header = CsvSupport.normalizeHeader(rawHeader == null ? "" : rawHeader);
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
}
