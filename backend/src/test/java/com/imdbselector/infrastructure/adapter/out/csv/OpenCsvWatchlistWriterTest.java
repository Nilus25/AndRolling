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

        MediaItem fullItem = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .tmdbId(278L)
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of("9.3"))
                .imdbVotes(2800000)
                .tmdbRating(Rating.of("8.7"))
                .tmdbVotes(26000)
                .runtimeMinutes(142)
                .originalLanguage("en")
                .imdbUrl("https://www.imdb.com/title/tt0111161/")
                .genres(Set.of(Genre.DRAMA, Genre.CRIME))
                .source(MetadataSource.TMDB)
                .build();
        MediaItem minimalItem = MediaItem.builder(MediaId.random(), "Upcoming Short", MediaType.SHORT)
                .imdbId(new ImdbId("tt9999999"))
                .originalTitle("Original Upcoming Short")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();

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

        MediaItem tmdbOnly = MediaItem.builder(MediaId.random(), "Fight Club", MediaType.MOVIE)
                .tmdbId(550L)
                .originalTitle("Fight Club")
                .director("David Fincher")
                .releaseYear(new ReleaseYear(1999))
                .tmdbRating(Rating.of("8.4"))
                .tmdbVotes(28000)
                .runtimeMinutes(139)
                .posterPath("/poster.jpg")
                .originalLanguage("en")
                .overview("Overview")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .build();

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
        CsvParseResult reparsed = parser.parseEntries(new ByteArrayInputStream(csvBytes));
        assertThat(reparsed.validEntries()).hasSize(4);
        assertThat(reparsed.validEntries().get(0).title()).isEqualTo("'=CMD|'/C calc'!A0");
    }

    private static MediaItem itemWithTitle(String id, String title) {
        return MediaItem.builder(MediaId.random(), title, MediaType.MOVIE)
                .imdbId(new ImdbId(id))
                .originalTitle(title)
                .director("Director")
                .releaseYear(new ReleaseYear(2020))
                .imdbRating(Rating.of("7.5"))
                .imdbVotes(100)
                .runtimeMinutes(500)
                .genres(Set.of(Genre.THRILLER))
                .source(MetadataSource.CSV)
                .build();
    }
}
