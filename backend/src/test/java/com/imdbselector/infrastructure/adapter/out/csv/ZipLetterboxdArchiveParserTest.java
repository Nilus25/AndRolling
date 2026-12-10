package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.valueobject.Rating;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZipLetterboxdArchiveParserTest {

    @Test
    void parsesFullLetterboxdArchiveFormatSafely() throws IOException {
        byte[] zipBytes = buildZip(zos -> {
            writeEntry(zos, "watched.csv", """
                    Date,Name,Year,Letterboxd URI
                    2020-04-12,The Matrix,1999,https://boxd.it/2a1m
                    """);
            writeEntry(zos, "ratings.csv", """
                    Date,Name,Year,Letterboxd URI,Rating
                    2022-02-02,The Matrix,1999,https://boxd.it/2a1m,4.5
                    """);
            writeEntry(zos, "diary.csv", """
                    Date,Name,Year,Letterboxd URI,Rating,Rewatch,Tags,Watched Date
                    2021-04-12,The Matrix,1999,https://boxd.it/log1,4.5,Yes,,2021-04-10
                    """);
            writeEntry(zos, "reviews.csv", """
                    Date,Name,Year,Letterboxd URI,Rating,Rewatch,Review,Tags,Watched Date
                    2021-04-12,The Matrix,1999,https://boxd.it/log1,4.5,Yes,"First paragraph.

                    Second paragraph.",,2021-04-10
                    """);
            writeEntry(zos, "watchlist.csv", """
                    Date,Name,Year,Letterboxd URI
                    2020-12-07,The Queen's Gambit,2020,https://boxd.it/s1Ym
                    """);
            writeEntry(zos, "lists/horror.csv", """
                    Letterboxd list export v7
                    Date,Name,Tags,URL,Description
                    2020-04-12,Horror Favorites,"allstats, genre",https://boxd.it/list1,"Scary
                    films"

                    Position,Name,Year,URL,Description
                    1,It Chapter Two,2019,https://boxd.it/h10u,IT Saga
                    """);
            writeEntry(zos, "orphaned/reviews.csv", """
                    Date,Name,Year,Letterboxd URI,Rating,Rewatch,Review,Tags,Watched Date
                    2021-07-09,Young Royals,2021,,4,,Great series,,2021-07-08
                    """);
            writeEntry(zos, "comments.csv", "Date,Content,Comment\n2021-01-01,https://boxd.it/1,ignored\n");
            writeEntry(zos, "deleted/diary.csv", "Date,Name,Year,Letterboxd URI,Rating,Rewatch,Tags,Watched Date\n");
        });

        ZipLetterboxdArchiveParser parser = new ZipLetterboxdArchiveParser();
        LetterboxdArchive archive = parser.parse(new ByteArrayInputStream(zipBytes));

        assertThat(archive.watched()).hasSize(1);
        assertThat(archive.ratings()).hasSize(1);
        assertThat(archive.ratings().getFirst().scaledRating()).isEqualTo(Rating.of("9.0"));
        assertThat(archive.diary()).hasSize(1);
        assertThat(archive.diary().getFirst().watchedDate()).isEqualTo(LocalDate.of(2021, 4, 10));
        assertThat(archive.reviews()).hasSize(1);
        assertThat(archive.reviews().getFirst().reviewText()).contains("Second paragraph.");
        assertThat(archive.watchlist()).hasSize(1);
        assertThat(archive.lists()).hasSize(1);
        assertThat(archive.lists().getFirst().slug()).isEqualTo("horror");
        assertThat(archive.lists().getFirst().name()).isEqualTo("Horror Favorites");
        assertThat(archive.lists().getFirst().tags()).containsExactly("allstats", "genre");
        assertThat(archive.lists().getFirst().items()).hasSize(1);
        assertThat(archive.orphanedReviews()).hasSize(1);
        assertThat(archive.orphanedReviews().getFirst().title()).isEqualTo("Young Royals");
    }

    @Test
    void rejectsZipSlipAndZipBombAndExcessEntries() throws IOException {
        ZipLetterboxdArchiveParser parser = new ZipLetterboxdArchiveParser(5, 200, 300, 100);

        byte[] zipSlip = buildZip(zos -> writeEntry(zos, "../../etc/passwd", "x"));
        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(zipSlip)))
                .isInstanceOf(InvalidCsvException.class)
                .hasMessageContaining("path traversal");

        byte[] oversizedEntry = buildZip(zos -> writeEntry(zos, "watched.csv", "a".repeat(250)));
        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(oversizedEntry)))
                .isInstanceOf(InvalidCsvException.class)
                .hasMessageContaining("single-file limit");

        byte[] tooManyEntries = buildZip(zos -> {
            for (int i = 0; i < 6; i++) {
                writeEntry(zos, "lists/l" + i + ".csv", "x");
            }
        });
        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(tooManyEntries)))
                .isInstanceOf(InvalidCsvException.class)
                .hasMessageContaining("maximum entry limit");
    }

    @FunctionalInterface
    private interface ZipPopulator {
        void populate(ZipOutputStream zos) throws IOException;
    }

    private static byte[] buildZip(ZipPopulator populator) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            populator.populate(zos);
        }
        return baos.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
