package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.opencsv.CSVReader;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OpenCsvWatchlistWriterTest {

    @Test
    void writesExactImdbHeadersAndRoundTripsThroughParser() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(fixedClock);

        MediaItem fullItem = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                Rating.of("9.3"),
                142,
                2800000,
                MediaType.MOVIE,
                "https://www.imdb.com/title/tt0111161/",
                Set.of(Genre.DRAMA, Genre.CRIME),
                MetadataSource.CSV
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

        byte[] csvBytes = writer.write(List.of(fullItem, minimalItem));

        try (CSVReader reader = new CSVReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            assertThat(rows).hasSize(3);
            assertThat(rows.get(0)).containsExactly(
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
            );
            assertThat(rows.get(1)).containsExactly(
                    "1",
                    "tt0111161",
                    "2026-11-30",
                    "2026-11-30",
                    "",
                    "The Shawshank Redemption",
                    "The Shawshank Redemption",
                    "https://www.imdb.com/title/tt0111161/",
                    "Movie",
                    "9.3",
                    "142",
                    "1994",
                    "Crime, Drama",
                    "2800000",
                    "",
                    "Frank Darabont",
                    "",
                    ""
            );
            assertThat(rows.get(2)).containsExactly(
                    "2",
                    "tt9999999",
                    "2026-11-30",
                    "2026-11-30",
                    "",
                    "Upcoming Short",
                    "Original Upcoming Short",
                    "https://www.imdb.com/title/tt9999999/",
                    "Short",
                    "",
                    "",
                    "",
                    "Drama",
                    "",
                    "",
                    "",
                    "",
                    ""
            );
        }

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        List<MediaItem> reparsed = parser.parse(new ByteArrayInputStream(csvBytes));
        assertThat(reparsed).hasSize(2);
        assertThat(reparsed.get(0).imdbId()).isEqualTo(fullItem.imdbId());
        assertThat(reparsed.get(0).title()).isEqualTo(fullItem.title());
        assertThat(reparsed.get(0).originalTitle()).isEqualTo(fullItem.title());
        assertThat(reparsed.get(0).director()).isEqualTo(fullItem.director());
        assertThat(reparsed.get(0).releaseYear()).isEqualTo(fullItem.releaseYear());
        assertThat(reparsed.get(0).rating()).isEqualTo(fullItem.rating());
        assertThat(reparsed.get(0).runtimeMinutes()).isEqualTo(fullItem.runtimeMinutes());
        assertThat(reparsed.get(0).numVotes()).isEqualTo(fullItem.numVotes());
        assertThat(reparsed.get(0).mediaType()).isEqualTo(fullItem.mediaType());
        assertThat(reparsed.get(0).imdbUrl()).isEqualTo(fullItem.imdbUrl());
        assertThat(reparsed.get(0).genres()).isEqualTo(fullItem.genres());

        assertThat(reparsed.get(1).imdbId()).isEqualTo(minimalItem.imdbId());
        assertThat(reparsed.get(1).title()).isEqualTo(minimalItem.title());
        assertThat(reparsed.get(1).originalTitle()).isEqualTo(minimalItem.originalTitle());
        assertThat(reparsed.get(1).mediaType()).isEqualTo(MediaType.SHORT);
        assertThat(reparsed.get(1).genres()).containsExactly(Genre.DRAMA);
    }

    @Test
    void handlesNullImdbIdAndNullImdbUrlSafely() throws Exception {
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
            assertThat(rows.get(1)[1]).isEmpty();
            assertThat(rows.get(1)[7]).isEmpty();
            assertThat(rows.get(1)[9]).isEqualTo("8.4");
            assertThat(rows.get(1)[13]).isEqualTo("28000");
        }
    }

    @Test
    void neutralizesCsvFormulaInjectionPayloadsAndRemainsParseable() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(fixedClock);

        List<MediaItem> dangerousItems = List.of(
                itemWithText("tt0000001", "=CMD|'/C calc'!A0", "+Original", "@Director"),
                itemWithText("tt0000002", "-1+1", "-NegTitle", "@AtDirector"),
                itemWithText("tt0000003", "+SUM(A1:A2)", "=HYPERLINK(\"http://evil\")", "-EvilDirector")
        );

        byte[] csvBytes = writer.write(dangerousItems);

        try (CSVReader reader = new CSVReader(
                new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8))) {
            List<String[]> rows = reader.readAll();
            assertThat(rows).hasSize(4);
            assertThat(rows.get(1)[5]).isEqualTo("'=CMD|'/C calc'!A0");
            assertThat(rows.get(1)[6]).isEqualTo("'+Original");
            assertThat(rows.get(1)[15]).isEqualTo("'@Director");

            assertThat(rows.get(2)[5]).isEqualTo("'-1+1");
            assertThat(rows.get(2)[6]).isEqualTo("'-NegTitle");
            assertThat(rows.get(2)[15]).isEqualTo("'@AtDirector");

            assertThat(rows.get(3)[5]).isEqualTo("'+SUM(A1:A2)");
            assertThat(rows.get(3)[6]).isEqualTo("'=HYPERLINK(\"http://evil\")");
            assertThat(rows.get(3)[15]).isEqualTo("'-EvilDirector");
        }

        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("\tTabPayload")).isEqualTo("'\tTabPayload");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("\rCrPayload")).isEqualTo("'\rCrPayload");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("Safe Title")).isEqualTo("Safe Title");
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell("")).isEmpty();
        assertThat(OpenCsvWatchlistWriter.sanitizeCsvCell(null)).isEmpty();

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        List<MediaItem> reparsed = parser.parse(new ByteArrayInputStream(csvBytes));
        assertThat(reparsed).hasSize(3);
        assertThat(reparsed.get(0).title()).isEqualTo("'=CMD|'/C calc'!A0");
    }

    private static MediaItem itemWithText(String id, String title, String originalTitle, String director) {
        return new MediaItem(
                MediaId.random(),
                new ImdbId(id),
                title,
                originalTitle,
                director,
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
