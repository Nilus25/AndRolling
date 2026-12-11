package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.ResolutionResult;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkipReason;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.UserBackupDocument;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogImportResolutionTest {
    @Test
    void prevalidates_csv_checks_db_first_and_enforces_lookup_cap() {
        InMemoryMediaItemRepository repo = new InMemoryMediaItemRepository();
        MediaItem existing = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                Rating.of("9.3"),
                142,
                2_900_000,
                MediaType.MOVIE,
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.CSV
        );
        repo.insertMissing(List.of(existing));

        StringBuilder csv = new StringBuilder("Const,Title,Title Type\n");
        csv.append("bad-id,Broken,Movie\n");
        csv.append("tt0000001,Ep 1,TV Episode\n");
        csv.append("tt0111161,Existing Movie,Movie\n");
        for (int i = 1; i <= 52; i++) {
            csv.append(String.format("tt%07d,Missing %d,Movie\n", 1000 + i, i));
        }

        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();
        CsvParseResult parsed = parser.parseEntries(
                new ByteArrayInputStream(csv.toString().getBytes(StandardCharsets.UTF_8)));

        AtomicInteger lookupCalls = new AtomicInteger(0);
        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                int call = lookupCalls.incrementAndGet();
                if (call == 1) {
                    return new LookupOutcome.NotFound();
                }
                return new LookupOutcome.Found(new MediaItem(
                        MediaId.random(),
                        imdbId,
                        1000L + call,
                        "Catalog Title " + call,
                        null,
                        "Director",
                        new ReleaseYear(2020),
                        null,
                        null,
                        Rating.of("7.5"),
                        500,
                        null,
                        null,
                        100,
                        MediaType.MOVIE,
                        null,
                        "en",
                        null,
                        null,
                        Set.of(Genre.DRAMA),
                        MetadataSource.TMDB,
                        null
                ));
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<MediaItem> enrichFromOmdb(MediaItem item) {
                return Optional.empty();
            }
        };

        ResolutionResult result = CatalogMediaResolution.resolveEntries(
                repo, lookupPort, parsed, CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP);

        assertEquals(50, lookupCalls.get());
        assertEquals(1, result.report().linkedCount());
        assertEquals(49, result.report().newlyCatalogedCount());
        assertEquals(5, result.report().skippedItems().size());
        assertEquals(SkipReason.INVALID_IMDB_ID, result.report().skippedItems().get(0).reason());
        assertEquals(SkipReason.UNSUPPORTED_MEDIA_TYPE, result.report().skippedItems().get(1).reason());
        assertEquals(SkipReason.NOT_FOUND, result.report().skippedItems().get(2).reason());
        assertEquals(SkipReason.LOOKUP_CAP_REACHED, result.report().skippedItems().get(3).reason());
        assertEquals(SkipReason.LOOKUP_CAP_REACHED, result.report().skippedItems().get(4).reason());
    }

    @Test
    void csv_writer_handles_tmdb_only_item_without_imdb_id() {
        OpenCsvWatchlistWriter writer = new OpenCsvWatchlistWriter(
                Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC));
        MediaItem tmdbOnly = new MediaItem(
                MediaId.random(),
                null,
                77777L,
                "Tmdb Only Movie",
                null,
                "Director",
                new ReleaseYear(2024),
                null,
                null,
                Rating.of("7.8"),
                320,
                null,
                null,
                98,
                MediaType.MOVIE,
                "/poster.jpg",
                "ca",
                "Overview",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );

        String csv = new String(writer.write(List.of(tmdbOnly)), StandardCharsets.UTF_8);
        assertTrue(csv.contains("Tmdb Only Movie"));
        assertTrue(csv.contains("77777"));
    }

    @Test
    void import_and_update_use_cases_execute_external_lookups_outside_transactions() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        User actor = userRepo.save(User.register("tx_tester", "hash", clock.instant()));
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryReviewRepository reviewRepo = new InMemoryReviewRepository();
        OpenCsvWatchlistParser parser = new OpenCsvWatchlistParser();

        AtomicBoolean insideTx = new AtomicBoolean(false);
        AtomicInteger lookupCallsOutsideTx = new AtomicInteger(0);
        TransactionPort trackingTx = new TransactionPort() {
            @Override
            public <T> T inTransaction(Supplier<T> action) {
                insideTx.set(true);
                try {
                    return action.get();
                } finally {
                    insideTx.set(false);
                }
            }

            @Override
            public void inTransaction(Runnable action) {
                inTransaction(() -> {
                    action.run();
                    return null;
                });
            }
        };

        MediaCatalogLookupPort lookupPort = new MediaCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByImdbId(ImdbId imdbId) {
                assertFalse(insideTx.get(), "External lookup must run outside TransactionPort");
                lookupCallsOutsideTx.incrementAndGet();
                return new LookupOutcome.Found(new MediaItem(
                        MediaId.random(),
                        imdbId,
                        9991L,
                        "Resolved Title",
                        null,
                        "Director",
                        new ReleaseYear(2024),
                        null,
                        null,
                        Rating.of("8.0"),
                        1000,
                        null,
                        null,
                        100,
                        MediaType.MOVIE,
                        null,
                        "en",
                        null,
                        null,
                        Set.of(Genre.DRAMA),
                        MetadataSource.TMDB,
                        null
                ));
            }

            @Override
            public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
                return List.of();
            }

            @Override
            public Optional<MediaItem> enrichFromOmdb(MediaItem item) {
                assertFalse(insideTx.get(), "External OMDb enrichment must run outside TransactionPort");
                return Optional.empty();
            }
        };

        ImportWatchlistUseCase importWatchlist = new ImportWatchlistUseCase(
                wlRepo, mediaRepo, parser, lookupPort, null, userRepo, reviewRepo, trackingTx, clock);
        byte[] csvBytes = "Const,Title,Title Type\ntt9000001,Movie 1,Movie\n".getBytes(StandardCharsets.UTF_8);
        Watchlist imported = importWatchlist.executeWithReport(
                actor.id(), "Outside Tx List", new ByteArrayInputStream(csvBytes), false, false).watchlist();
        assertThat(lookupCallsOutsideTx.get()).isEqualTo(1);

        UpdateWatchlistUseCase updateWatchlist = new UpdateWatchlistUseCase(
                wlRepo, mediaRepo, userRepo, reviewRepo, parser, lookupPort, null, trackingTx, clock);
        byte[] updateCsvBytes = "Const,Title,Title Type\ntt9000002,Movie 2,Movie\n".getBytes(StandardCharsets.UTF_8);
        updateWatchlist.executeWithReport(
                actor.id(), imported.id(), new ByteArrayInputStream(updateCsvBytes),
                Set.of(), Set.of(), Set.of(), false, false);
        assertThat(lookupCallsOutsideTx.get()).isEqualTo(2);

        ImportImdbRatingsUseCase importRatings = new ImportImdbRatingsUseCase(
                userRepo, mediaRepo, reviewRepo, parser, lookupPort, null, trackingTx, clock);
        byte[] ratingsCsvBytes = "Const,Title,Title Type,Your Rating,Date Rated\ntt9000003,Movie 3,Movie,8,2026-05-01\n"
                .getBytes(StandardCharsets.UTF_8);
        importRatings.execute(actor.id(), new ByteArrayInputStream(ratingsCsvBytes), false);
        assertThat(lookupCallsOutsideTx.get()).isEqualTo(3);

        ImportUserDataUseCase importBackup = new ImportUserDataUseCase(
                userRepo, wlRepo, new InMemoryWatchlistSubscriptionRepository(), null, null, reviewRepo, null, mediaRepo, lookupPort, trackingTx, clock);
        UserBackupDocument backupDoc = new UserBackupDocument(
                UserBackupDocument.SUPPORTED_SCHEMA_VERSION,
                clock.instant(),
                actor.name(),
                null,
                List.of(new UserBackupDocument.ProgressEntry(
                        new TitleRef(new ImdbId("tt9000004"), null, MediaType.MOVIE, "Movie 4", 2024),
                        com.imdbselector.domain.valueobject.ProgressStatus.SEEN
                )),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );
        importBackup.execute(actor.id(), backupDoc, false);
        assertThat(lookupCallsOutsideTx.get()).isEqualTo(4);
    }
}
