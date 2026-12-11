package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSyncStateRepository;
import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JooqRepositoriesIntegrationTest extends PostgresTestBase {

    @Test
    void batchesOverFiveHundredMediaItemsAndProjectsWatchlistItemCounts() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);

        User owner = User.register("BatchOwner", "hash", clock.instant());
        userRepo.save(owner);

        List<MediaItem> batch = new ArrayList<>();
        List<MediaId> ids = new ArrayList<>();
        for (int i = 1; i <= 550; i++) {
            MediaId mediaId = MediaId.random();
            ImdbId imdbId = new ImdbId(String.format("tt%07d", i));
            ids.add(mediaId);
            batch.add(MediaItem.builder(mediaId, "Movie " + i, MediaType.MOVIE)
                    .imdbId(imdbId)
                    .director("Director " + i)
                    .releaseYear(new ReleaseYear(2000 + (i % 25)))
                    .imdbRating(Rating.of(7.5))
                    .genres(Set.of(Genre.DRAMA, Genre.ACTION))
                    .source(MetadataSource.CSV)
                    .build());
        }

        mediaRepo.insertMissing(batch);
        Watchlist saved = watchlistRepo.save(Watchlist.create(owner.id(), "Big List", ids, clock.instant()));
        watchlistRepo.updateVisibility(saved.id(), WatchlistVisibility.PUBLIC, "sharecode0123456789abcdef", clock.instant());

        List<WatchlistSummaryProjection> summaries = watchlistRepo.findSummariesByOwner(owner.id());
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).itemCount()).isEqualTo(550);
        assertThat(summaries.get(0).visibility()).isEqualTo(WatchlistVisibility.PUBLIC);

        List<WatchlistSummaryProjection> publicSummaries = watchlistRepo.findPublicSummaries();
        assertThat(publicSummaries).hasSize(1);
        assertThat(publicSummaries.get(0).itemCount()).isEqualTo(550);

        Watchlist reloaded = watchlistRepo.findByShareCode("sharecode0123456789abcdef").orElseThrow();
        assertThat(reloaded.mediaItemIds()).hasSize(550);
        assertThat(reloaded.official()).isFalse();

        Watchlist official = watchlistRepo.save(Watchlist.createOfficial(
                owner.id(), "Official Showcase", List.of(ids.get(0)), clock.instant()));
        List<WatchlistSummaryProjection> officialOnly = watchlistRepo.findOfficialPublicSummaries();
        assertThat(officialOnly).hasSize(1);
        assertThat(officialOnly.get(0).id()).isEqualTo(official.id());
        assertThat(officialOnly.get(0).official()).isTrue();
        assertThat(watchlistRepo.findPublicSummaries()).hasSize(2);
    }

    @Test
    void concurrentSeenUpdatesAndAtomicMutationsPreserveAllData() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);

        User user = User.register("ConcurrentUser", "hash1", clock.instant());
        userRepo.save(user);

        MediaId id1 = MediaId.random();
        MediaId id2 = MediaId.random();
        mediaRepo.insertMissing(List.of(
                MediaItem.builder(id1, "One", MediaType.MOVIE)
                        .imdbId(new ImdbId("tt0000001"))
                        .director("D1")
                        .genres(Set.of(Genre.DRAMA))
                        .source(MetadataSource.CSV)
                        .build(),
                MediaItem.builder(id2, "Two", MediaType.MOVIE)
                        .imdbId(new ImdbId("tt0000002"))
                        .director("D2")
                        .genres(Set.of(Genre.COMEDY))
                        .source(MetadataSource.CSV)
                        .build()
        ));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> f1 = pool.submit(() -> {
                ready.countDown();
                go.await();
                userRepo.addSeenMedia(user.id(), id1, clock.instant());
                return null;
            });
            Future<?> f2 = pool.submit(() -> {
                ready.countDown();
                go.await();
                userRepo.addSeenMedia(user.id(), id2, clock.instant());
                return null;
            });
            ready.await();
            go.countDown();
            f1.get();
            f2.get();
        }

        userRepo.updateQueryFlavor(user.id(), QueryFlavor.MOVIE_GEEK);
        int nextVersion = userRepo.updatePasswordHashAndIncrementTokenVersion(user.id(), "hash2");
        assertThat(nextVersion).isEqualTo(1);

        User reloaded = userRepo.findById(user.id()).orElseThrow();
        assertThat(reloaded.seenMediaIds()).containsExactlyInAnyOrder(id1, id2);
        assertThat(reloaded.queryFlavor()).isEqualTo(QueryFlavor.MOVIE_GEEK);
        assertThat(reloaded.tokenVersion()).isEqualTo(1);
    }

    @Test
    void tracksInProgressDistinctFromSeenAndPromotesOnMarkSeen() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Clock clock = Clock.fixed(t0, ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);

        User user = userRepo.save(User.register("episodic-user", "hash1", t0));
        MediaId movieId = MediaId.random();
        MediaId seriesId = MediaId.random();
        mediaRepo.upsertAuthoritative(List.of(
                MediaItem.builder(movieId, "Movie One", MediaType.MOVIE)
                        .imdbId(new ImdbId("tt0100001"))
                        .director("D1")
                        .genres(Set.of(Genre.DRAMA))
                        .source(MetadataSource.CSV)
                        .build(),
                MediaItem.builder(seriesId, "Series Two", MediaType.TV_SERIES)
                        .imdbId(new ImdbId("tt0100002"))
                        .director("D2")
                        .genres(Set.of(Genre.DRAMA))
                        .source(MetadataSource.CSV)
                        .build()
        ));

        userRepo.addSeenMedia(user.id(), movieId, t0);
        userRepo.addInProgressMedia(user.id(), seriesId, t0);

        User loaded = userRepo.findById(user.id()).orElseThrow();
        assertThat(loaded.seenMediaIds()).containsExactly(movieId);
        assertThat(loaded.inProgressMediaIds()).containsExactly(seriesId);

        assertThat(userRepo.findAllAdminSummaries())
                .filteredOn(s -> s.id().equals(user.id()))
                .singleElement()
                .satisfies(s -> assertThat(s.seenCount()).isEqualTo(1));

        userRepo.removeSeenMedia(user.id(), seriesId);
        assertThat(userRepo.findById(user.id()).orElseThrow().inProgressMediaIds()).containsExactly(seriesId);

        userRepo.addSeenMedia(user.id(), seriesId, t0.plusSeconds(60));
        User promoted = userRepo.findById(user.id()).orElseThrow();
        assertThat(promoted.seenMediaIds()).containsExactlyInAnyOrder(movieId, seriesId);
        assertThat(promoted.inProgressMediaIds()).isEmpty();

        assertThat(userRepo.findAllAdminSummaries())
                .filteredOn(s -> s.id().equals(user.id()))
                .singleElement()
                .satisfies(s -> assertThat(s.seenCount()).isEqualTo(2));

        userRepo.addInProgressMedia(user.id(), seriesId, t0.plusSeconds(120));
        User afterConflict = userRepo.findById(user.id()).orElseThrow();
        assertThat(afterConflict.seenMediaIds()).containsExactlyInAnyOrder(movieId, seriesId);
        assertThat(afterConflict.inProgressMediaIds()).isEmpty();

        userRepo.removeSeenMedia(user.id(), seriesId);
        userRepo.addInProgressMedia(user.id(), seriesId, t0.plusSeconds(180));
        userRepo.removeInProgressMedia(user.id(), seriesId);
        assertThat(userRepo.findById(user.id()).orElseThrow().inProgressMediaIds()).isEmpty();
    }

    @Test
    void enforcesAuthoritativeInsertMissingVsUpsertAuthoritativeNullableImdbAndSyncState() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Clock clock = Clock.fixed(t0, ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqCatalogSyncStateRepository syncRepo = new JooqCatalogSyncStateRepository(dsl);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);

        MediaItem authoritative = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .tmdbId(278L)
                .originalTitle("The Shawshank Redemption")
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .imdbRating(Rating.of("9.3"))
                .imdbVotes(2_900_000)
                .tmdbRating(Rating.of("8.7"))
                .tmdbVotes(27_000)
                .rtCriticScore(91)
                .metacriticScore(82)
                .runtimeMinutes(142)
                .posterPath("/9cqNxx0GxF0bflZmeSMuL5tnGzr.jpg")
                .originalLanguage("en")
                .overview("Framed in the 1940s...")
                .imdbUrl("https://www.imdb.com/title/tt0111161/")
                .genres(Set.of(Genre.DRAMA, Genre.CRIME))
                .source(MetadataSource.COMPOSITE)
                .omdbEnrichedAt(t0)
                .build();
        mediaRepo.upsertAuthoritative(List.of(authoritative));

        MediaItem csvAttempt = MediaItem.builder(MediaId.random(), "Overwritten Title", MediaType.SHORT)
                .imdbId(new ImdbId("tt0111161"))
                .director("Bad Director")
                .releaseYear(new ReleaseYear(1995))
                .imdbRating(Rating.of("1.0"))
                .genres(Set.of(Genre.COMEDY))
                .source(MetadataSource.CSV)
                .build();
        mediaRepo.insertMissing(List.of(csvAttempt));

        MediaItem reloadedAuth = mediaRepo.findByImdbId(new ImdbId("tt0111161")).orElseThrow();
        assertThat(reloadedAuth.id()).isEqualTo(authoritative.id());
        assertThat(reloadedAuth.title()).isEqualTo("The Shawshank Redemption");
        assertThat(reloadedAuth.imdbRating()).isEqualTo(Rating.of("9.3"));
        assertThat(reloadedAuth.rtCriticScore()).isEqualTo(91);
        assertThat(reloadedAuth.metacriticScore()).isEqualTo(82);
        assertThat(reloadedAuth.genres()).containsExactlyInAnyOrder(Genre.DRAMA, Genre.CRIME);

        MediaItem tmdbUpdate = MediaItem.builder(MediaId.random(), "The Shawshank Redemption", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0111161"))
                .tmdbId(278L)
                .originalTitle("The Shawshank Redemption")
                .director("Frank Darabont")
                .releaseYear(new ReleaseYear(1994))
                .tmdbRating(Rating.of("8.8"))
                .tmdbVotes(28_000)
                .runtimeMinutes(142)
                .posterPath("/9cqNxx0GxF0bflZmeSMuL5tnGzr.jpg")
                .originalLanguage("en")
                .overview("Updated overview")
                .genres(Set.of(Genre.DRAMA, Genre.CRIME))
                .source(MetadataSource.TMDB)
                .build();
        mediaRepo.upsertAuthoritative(List.of(tmdbUpdate));
        MediaItem merged = mediaRepo.findByTmdbId(278L).orElseThrow();
        assertThat(merged.id()).isEqualTo(authoritative.id());
        assertThat(merged.tmdbRating()).isEqualTo(Rating.of("8.8"));
        assertThat(merged.rtCriticScore()).isEqualTo(91);
        assertThat(merged.omdbEnrichedAt()).isEqualTo(t0);

        MediaItem tmdbOnly = MediaItem.builder(MediaId.random(), "Festival Short", MediaType.SHORT)
                .tmdbId(999999L)
                .director("Director")
                .releaseYear(new ReleaseYear(2024))
                .tmdbRating(Rating.of("7.6"))
                .tmdbVotes(450)
                .runtimeMinutes(18)
                .posterPath("/short.jpg")
                .originalLanguage("ca")
                .overview("Catalan festival short")
                .genres(Set.of(Genre.SHORT))
                .source(MetadataSource.TMDB)
                .build();
        mediaRepo.insertMissing(List.of(tmdbOnly));
        MediaItem reloadedTmdbOnly = mediaRepo.findByTmdbIds(List.of(999999L)).get(0);
        assertThat(reloadedTmdbOnly.imdbId()).isNull();
        assertThat(reloadedTmdbOnly.imdbUrl()).isNull();
        assertThat(reloadedTmdbOnly.rating()).isEqualTo(Rating.of("7.6"));

        MediaItem needsBackfillAndOmdb = MediaItem.builder(MediaId.random(), "The Godfather", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0068646"))
                .director("Francis Ford Coppola")
                .releaseYear(new ReleaseYear(1972))
                .imdbRating(Rating.of("9.2"))
                .genres(Set.of(Genre.CRIME, Genre.DRAMA))
                .source(MetadataSource.CSV)
                .build();
        mediaRepo.insertMissing(List.of(needsBackfillAndOmdb));

        assertThat(mediaRepo.findDistinctGenres())
                .containsExactly(Genre.CRIME, Genre.DRAMA, Genre.SHORT);
        assertThat(mediaRepo.findDistinctMediaTypes())
                .containsExactly(MediaType.MOVIE, MediaType.SHORT);
        assertThat(mediaRepo.findMinReleaseYear()).contains(1972);
        assertThat(mediaRepo.findItemsNeedingTmdbBackfill(10))
                .extracting(MediaItem::id)
                .containsExactly(needsBackfillAndOmdb.id());
        assertThat(mediaRepo.findItemsNeedingOmdbEnrichment(10))
                .extracting(MediaItem::id)
                .containsExactly(needsBackfillAndOmdb.id());

        syncRepo.save(new CatalogSyncStateRepository.SyncState("movie_popular", 3, t0));
        CatalogSyncStateRepository.SyncState loadedState = syncRepo.findByFeedName("movie_popular").orElseThrow();
        assertThat(loadedState.nextPage()).isEqualTo(3);
        assertThat(loadedState.lastRunAt()).isEqualTo(t0);
        assertThat(syncRepo.findAll()).hasSize(1);

        User owner = User.register("RestrictOwner", "hash", t0);
        owner.recordGenerated(authoritative.id(), t0);
        userRepo.save(owner);
        watchlistRepo.save(Watchlist.create(owner.id(), "Protected", List.of(authoritative.id()), t0));
        assertThatThrownBy(() -> userRepo.deleteById(owner.id()))
                .isInstanceOf(DataAccessException.class);
    }
}
