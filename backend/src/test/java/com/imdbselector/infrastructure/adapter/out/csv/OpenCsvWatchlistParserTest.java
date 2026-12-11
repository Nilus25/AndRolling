package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.SkipReason;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.Rating;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

class OpenCsvWatchlistParserTest {

    @Test
    void parsesHeaderMappedImdbCsvWithMissingOptionalValuesAndSkipsUnsupportedTitleTypes() {
        String csv = """
                Position,Const,Created,Modified,Description,Title,URL,Title Type,IMDb Rating,Runtime (mins),Year,Genres,Num Votes,Release Date,Directors
                1,tt0111161,2024-01-01,2024-01-01,,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,142,1994,"Drama, Crime",2800000,1994-09-23,Frank Darabont
                2,tt0820093,2024-01-01,2024-01-01,,Unsupported Video,https://www.imdb.com/title/tt0820093/,Video,8.0,90,2000,Drama,1000,2000-01-01,Director
                3,tt9999999,2024-01-01,2024-01-01,,Upcoming Short,https://www.imdb.com/title/tt9999999/,Short,,,,Drama,,,""
                """;

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult result = parser.parseEntries(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
        List<MediaItem> items = result.validEntries().stream()
                .map(CsvParseResultEntry -> CsvParseResultEntry.seedItem())
                .filter(Objects::nonNull)
                .toList();

        assertThat(result.skippedEntries()).hasSize(1);
        assertThat(result.skippedEntries().get(0).reason()).isEqualTo(SkipReason.UNSUPPORTED_MEDIA_TYPE);
        assertThat(items).hasSize(2);
        assertThat(items.get(0).id()).isNotNull();
        assertThat(items.get(0).imdbId()).isEqualTo(new ImdbId("tt0111161"));
        assertThat(items.get(0).rating()).isEqualTo(Rating.of(9.3));
        assertThat(items.get(0).genres()).containsExactlyInAnyOrder(Genre.DRAMA, Genre.CRIME);
        assertThat(items.get(1).id()).isNotNull();
        assertThat(items.get(1).mediaType()).isEqualTo(MediaType.SHORT);
        assertThat(items.get(1).rating()).isNull();
        assertThat(items.get(1).releaseYear()).isNull();
    }

    @Test
    void normalizesImdbTitleTypeVariantsAndParsesRatingsNotesAndYears() {
        String csv = """
                Const,Your Rating,Date Rated,Title,Title Type,Year,Description
                tt0903747,9.5,2026-03-10,Breaking Bad,tvSeries,2008,Masterpiece
                tt7366338,10,2026-03-11,Chernobyl,tvMiniSeries,2019,
                tt0080117,7,2026-03-12,TV Film,tvMovie,1999,
                tt1234567,8,2026-03-13,Special Event,tvSpecial,2020,
                tt7654321,6,2026-03-14,Mini Short,tvShort,2021,
                tt9990001,8,2026-03-15,Episode 1,tvEpisode,2022,
                tt9990002,9,2026-03-16,Game Title,videoGame,2023,
                """;

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult result = parser.parseEntries(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(result.validEntries()).hasSize(5);
        assertThat(result.validEntries().get(0).mediaType()).isEqualTo(MediaType.TV_SERIES);
        assertThat(result.validEntries().get(0).releaseYear()).isEqualTo(2008);
        assertThat(result.validEntries().get(0).userRating()).isEqualTo(Rating.of("9.5"));
        assertThat(result.validEntries().get(0).lastWatchedAt()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(result.validEntries().get(0).note()).isEqualTo("Masterpiece");
        assertThat(result.validEntries().get(1).mediaType()).isEqualTo(MediaType.TV_MINI_SERIES);
        assertThat(result.validEntries().get(2).mediaType()).isEqualTo(MediaType.TV_MOVIE);
        assertThat(result.validEntries().get(3).mediaType()).isEqualTo(MediaType.TV_MOVIE);
        assertThat(result.validEntries().get(4).mediaType()).isEqualTo(MediaType.SHORT);

        assertThat(result.skippedEntries()).hasSize(2);
        assertThat(result.skippedEntries())
                .allMatch(entry -> entry.reason() == SkipReason.UNSUPPORTED_MEDIA_TYPE);
    }

    @Test
    void parsesStandaloneLetterboxdListV7AndWatchlistCsv() {
        String listCsv = """
                Letterboxd list export v7
                Date,Name,Tags,URL,Description
                2026-03-14,Horror Gems,horror,https://boxd.it/5ehFE,"Multi-line
                description"

                Position,Name,Year,URL,Description
                1,It Chapter Two,2019,https://boxd.it/h10u,IT Saga
                2,The Queen's Gambit,2020,https://boxd.it/s1Ym,
                """;

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult listResult = parser.parseEntries(new ByteArrayInputStream(listCsv.getBytes(StandardCharsets.UTF_8)));

        assertThat(listResult.suggestedWatchlistName()).isEqualTo("Horror Gems");
        assertThat(listResult.validEntries()).hasSize(2);
        assertThat(listResult.validEntries().get(0).title()).isEqualTo("It Chapter Two");
        assertThat(listResult.validEntries().get(0).releaseYear()).isEqualTo(2019);
        assertThat(listResult.validEntries().get(0).mediaType()).isNull();
        assertThat(listResult.validEntries().get(0).note()).isNull();

        String ratingsCsv = """
                Date,Name,Year,Letterboxd URI,Rating
                2026-01-10,Whiplash,2014,https://boxd.it/64fM,4.5
                """;
        CsvParseResult ratingsResult = parser.parseEntries(new ByteArrayInputStream(ratingsCsv.getBytes(StandardCharsets.UTF_8)));
        assertThat(ratingsResult.suggestedWatchlistName()).isNull();
        assertThat(ratingsResult.validEntries()).hasSize(1);
        assertThat(ratingsResult.validEntries().get(0).userRating()).isEqualTo(Rating.of("9.0"));
    }
}
