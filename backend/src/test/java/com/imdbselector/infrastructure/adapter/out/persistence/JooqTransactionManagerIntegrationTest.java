package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JooqTransactionManagerIntegrationTest extends PostgresTestBase {

    @Test
    void rollsBackNestedRepositoryWritesWhenOuterTransactionFails() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);

        User owner = User.register("RollbackUser", "hash", clock.instant());
        userRepo.save(owner);

        MediaItem item = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                "The Shawshank Redemption",
                "Frank Darabont",
                null,
                null,
                MediaType.MOVIE,
                null,
                Set.of(Genre.DRAMA, Genre.CRIME),
                MetadataSource.CSV
        );

        assertThatThrownBy(() -> txManager.inTransaction(() -> {
            mediaRepo.insertMissing(List.of(item));
            watchlistRepo.save(Watchlist.create(owner.id(), "Atomic List", List.of(item.id()), clock.instant()));
            throw new IllegalStateException("Simulated failure after nested dsl.transaction");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(dsl.fetchCount(MEDIA_ITEMS)).isZero();
        assertThat(dsl.fetchCount(MEDIA_ITEM_GENRES)).isZero();
        assertThat(dsl.fetchCount(WATCHLISTS)).isZero();
    }

    @Test
    void commitsMultiRepositoryWorkAtomicallyOnSuccess() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);

        User owner = User.register("CommitUser", "hash", clock.instant());
        userRepo.save(owner);

        MediaItem item = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0068646"),
                "The Godfather",
                "Francis Ford Coppola",
                null,
                null,
                MediaType.MOVIE,
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.CSV
        );

        txManager.inTransaction(() -> {
            mediaRepo.insertMissing(List.of(item));
            watchlistRepo.save(Watchlist.create(owner.id(), "Committed List", List.of(item.id()), clock.instant()));
        });

        assertThat(dsl.fetchCount(MEDIA_ITEMS)).isEqualTo(1);
        assertThat(dsl.fetchCount(MEDIA_ITEM_GENRES)).isEqualTo(1);
        assertThat(dsl.fetchCount(WATCHLISTS)).isEqualTo(1);
    }
}
