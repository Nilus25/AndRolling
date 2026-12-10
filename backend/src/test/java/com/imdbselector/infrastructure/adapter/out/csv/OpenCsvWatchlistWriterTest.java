package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistWriterPort.CsvExportRow;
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
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OpenCsvWatchlistWriterTest {

    @Test
    void writesLeanAndRollingHeadersWithPersonalStateAndRoundTripsThroughParser() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(fixedClock);

        MediaItem fullItem = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                278L,
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                Rating.of("9.3"),
                2800000,
                Rating.of("8.7"),
                26000,
                null,
                null,
                142,
                MediaType.MOVIE,
                null,
                "en",
                null,
                null,
                null,
                "https://www.imdb.com/title/tt0111161/",
                Set.of(Genre.DRAMA, Genre.CRIME),
                MetadataSource.TMDB,
                null
        );
        MediaItem minimalItem = new MediaItem(
                MediaId.random(),
                new ImdbId("tt9999999"),
                "Upcoming Short",
                "Original Upcoming Short",
                "",
                null,
                null,
                null,
                null,
                MediaType.SHORT,
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.CSV
        );

        byte[] csvBytes = writer.writeRows(List.of(
                new CsvExportRow(fullItem, ProgressStatus.SEEN, new BigDecimal("9.5"), LocalDate.of(2026, 11, 20)),
                new CsvExportRow(minimalItem)
        ));

        try (CSVReader reader = new CSVReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            assertThat(rows).hasSize(3);
            assertThat(rows.get(0)).containsExactly(
                    "IMDb ID",
                    "TMDB ID",
                    "Title Type",
                    "Title",
                    "Year",
                    "Watch Status",
                    "Your Rating",
                    "Last Watched"
            );
            assertThat(rows.get(1)).containsExactly(
                    "tt0111161",
                    "278",
                    "Movie",
                    "The Shawshank Redemption",
                    "1994",
                    "SEEN",
                    "9.5",
                    "2026-11-20"
            );
            assertThat(rows.get(2)).containsExactly(
                    "tt9999999",
                    "",
                    "Short",
                    "Upcoming Short",
                    "",
                    "",
                    "",
                    ""
            );
        }

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult parsed = parser.parseEntries(new ByteArrayInputStream(csvBytes));
        assertThat(parsed.skippedEntries()).isEmpty();
        assertThat(parsed.validEntries()).hasSize(2);
        assertThat(parsed.validEntries().get(0).imdbId()).isEqualTo(new ImdbId("tt0111161"));
        assertThat(parsed.validEntries().get(0).tmdbId()).isEqualTo(278L);
        assertThat(parsed.validEntries().get(0).mediaType()).isEqualTo(MediaType.MOVIE);
        assertThat(parsed.validEntries().get(0).title()).isEqualTo("The Shawshank Redemption");
        assertThat(parsed.validEntries().get(0).watchStatus()).isEqualTo(ProgressStatus.SEEN);
        assertThat(parsed.validEntries().get(0).userRating()).isEqualTo(Rating.ofOneDecimal(new BigDecimal("9.5")));
        assertThat(parsed.validEntries().get(0).lastWatchedAt()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(parsed.validEntries().get(1).mediaType()).isEqualTo(MediaType.SHORT);
        assertThat(parsed.validEntries().get(1).watchStatus()).isNull();
    }

    @Test
    void handlesNullImdbIdWithTmdbIdSafely() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(fixedClock);

        MediaItem tmdbOnly = new MediaItem(
                MediaId.random(),
                null,
                550L,
                "Fight Club",
                "Fight Club",
                "David Fincher",
                new ReleaseYear(1999),
                null,
                null,
                Rating.of("8.4"),
                28000,
                null,
                null,
                139,
                MediaType.MOVIE,
                "/poster.jpg",
                "en",
                "Overview",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );

        byte[] csvBytes = writer.write(List.of(tmdbOnly));
        try (CSVReader reader = new CSVReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            assertThat(rows).hasSize(2);
            assertThat(rows.get(1)[0]).isEmpty();
            assertThat(rows.get(1)[1]).isEqualTo("550");
            assertThat(rows.get(1)[2]).isEqualTo("Movie");
            assertThat(rows.get(1)[3]).isEqualTo("Fight Club");
            assertThat(rows.get(1)[4]).isEqualTo("1999");
        }

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult reparsed = parser.parseEntries(new ByteArrayInputStream(csvBytes));
        assertThat(reparsed.validEntries()).hasSize(1);
        assertThat(reparsed.validEntries().get(0).imdbId()).isNull();
        assertThat(reparsed.validEntries().get(0).tmdbId()).isEqualTo(550L);
        assertThat(reparsed.validEntries().get(0).mediaType()).isEqualTo(MediaType.MOVIE);
    }

    @Test
    void neutralizesCsvFormulaInjectionPayloadsAndRemainsParseable() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(fixedClock);

        List<MediaItem> dangerousItems = List.of(
                itemWithTitle("tt0000001", "=CMD|'/C calc'!A0"),
                itemWithTitle("tt0000002", "-1+1"),
                itemWithTitle("tt0000003", "+SUM(A1:A2)"),
                itemWithTitle("tt0000004", "@HYPERLINK(\"http://evil\")")
        );

        byte[] csvBytes = writer.write(dangerousItems);

        try (CSVReader reader = new CSVReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            assertThat(rows).hasSize(5);
            assertThat(rows.get(1)[3]).isEqualTo("'=CMD|'/C calc'!A0");
            assertThat(rows.get(2)[3]).isEqualTo("'-1+1");
            assertThat(rows.get(3)[3]).isEqualTo("'+SUM(A1:A2)");
            assertThat(rows.get(4)[3]).isEqualTo("'@HYPERLINK(\"http://evil\")");
        }

        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("\tTabPayload")).isEqualTo("'\tTabPayload");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("\rCrPayload")).isEqualTo("'\rCrPayload");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("Safe Title")).isEqualTo("Safe Title");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("")).isEmpty();
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell(null)).isEmpty();

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        List<MediaItem> reparsed = parser.parse(new ByteArrayInputStream(csvBytes));
        assertThat(reparsed).hasSize(4);
        assertThat(reparsed.get(0).title()).isEqualTo("'=CMD|'/C calc'!A0");
    }

    private static MediaItem itemWithTitle(String id, String title) {
        return new MediaItem(
                MediaId.random(),
                new ImdbId(id),
                title,
                title,
                "Director",
                new ReleaseYear(2020),
                Rating.of("7.5"),
                100,
                500,
                MediaType.MOVIE,
                null,
                Set.of(Genre.THRILLER),
                MetadataSource.CSV
        );
    }
}
