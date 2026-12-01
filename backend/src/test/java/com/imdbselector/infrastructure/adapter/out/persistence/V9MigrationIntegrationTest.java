package com.imdbselector.infrastructure.adapter.out.persistence;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;
import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class V9MigrationIntegrationTest {

    @Test
    void migratesPopulatedPreV9SchemaThroughV9CleaningUnsupportedRowsAndBackfillingUuids() {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
                .withDatabaseName("imdbselector_v9_mig")
                .withUsername("imdb")
                .withPassword("imdb")) {
            postgres.start();

            try (HikariDataSource ds = DatabaseConfig.createDataSource(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                Flyway.configure()
                        .dataSource(ds)
                        .locations("classpath:db/migration")
                        .target("8")
                        .load()
                        .migrate();

                DSLContext dsl = DSL.using(ds, SQLDialect.POSTGRES);
                UUID userId = UUID.randomUUID();
                UUID watchlistId = UUID.randomUUID();

                dsl.execute(
                        "INSERT INTO media_items (imdb_id, title, director, release_year, rating, media_type, imdb_url, source, num_votes) VALUES "
                                + "('tt0111161', 'The Shawshank Redemption', 'Frank Darabont', 1994, 9.3, 'Movie', 'https://www.imdb.com/title/tt0111161/', 'API', 2900000),"
                                + "('tt0820093', 'Unsupported Video', 'Someone', 2005, 7.1, 'Video', 'https://www.imdb.com/title/tt0820093/', 'CSV', 500)"
                );
                dsl.execute(
                        "INSERT INTO media_item_genres (imdb_id, genre) VALUES "
                                + "('tt0111161', 'Drama'),"
                                + "('tt0111161', 'Other'),"
                                + "('tt0820093', 'Drama')"
                );
                dsl.execute(
                        "INSERT INTO users (id, name, password_hash, last_generated_imdb_id, role) VALUES (?, 'LegacyUser', 'hash', 'tt0820093', 'USER')",
                        userId
                );
                dsl.execute(
                        "INSERT INTO watchlists (id, owner_user_id, name, visibility) VALUES (?, ?, 'LegacyList', 'PRIVATE')",
                        watchlistId, userId
                );
                dsl.execute(
                        "INSERT INTO watchlist_items (watchlist_id, imdb_id) VALUES (?, 'tt0111161'), (?, 'tt0820093')",
                        watchlistId, watchlistId
                );
                dsl.execute(
                        "INSERT INTO user_seen_media (user_id, imdb_id) VALUES (?, 'tt0111161'), (?, 'tt0820093')",
                        userId, userId
                );

                Flyway.configure()
                        .dataSource(ds)
                        .locations("classpath:db/migration")
                        .load()
                        .migrate();

                assertThat(dsl.fetchCount(MEDIA_TYPES)).isEqualTo(5);
                assertThat(dsl.fetchCount(GENRES)).isEqualTo(27);
                assertThat(dsl.fetchCount(MEDIA_ITEMS)).isEqualTo(1);
                assertThat(dsl.fetchCount(MEDIA_ITEM_GENRES)).isEqualTo(1);
                assertThat(dsl.fetchCount(WATCHLIST_ITEMS)).isEqualTo(1);
                assertThat(dsl.fetchCount(USER_SEEN_MEDIA)).isEqualTo(1);

                UUID migratedMediaId = dsl.select(MEDIA_ITEMS.ID)
                        .from(MEDIA_ITEMS)
                        .where(MEDIA_ITEMS.IMDB_ID.eq("tt0111161"))
                        .fetchOne(MEDIA_ITEMS.ID);
                assertThat(migratedMediaId).isNotNull();

                assertThat(dsl.select(MEDIA_ITEMS.IMDB_RATING)
                        .from(MEDIA_ITEMS)
                        .where(MEDIA_ITEMS.ID.eq(migratedMediaId))
                        .fetchOne(MEDIA_ITEMS.IMDB_RATING))
                        .isEqualByComparingTo(new BigDecimal("9.3"));
                assertThat(dsl.select(MEDIA_ITEMS.IMDB_VOTES)
                        .from(MEDIA_ITEMS)
                        .where(MEDIA_ITEMS.ID.eq(migratedMediaId))
                        .fetchOne(MEDIA_ITEMS.IMDB_VOTES))
                        .isEqualTo(2_900_000);
                assertThat(dsl.select(MEDIA_ITEMS.SOURCE)
                        .from(MEDIA_ITEMS)
                        .where(MEDIA_ITEMS.ID.eq(migratedMediaId))
                        .fetchOne(MEDIA_ITEMS.SOURCE))
                        .isEqualTo("COMPOSITE");

                assertThat(dsl.select(WATCHLIST_ITEMS.MEDIA_ID)
                        .from(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlistId))
                        .fetchOne(WATCHLIST_ITEMS.MEDIA_ID))
                        .isEqualTo(migratedMediaId);
                assertThat(dsl.select(USER_SEEN_MEDIA.MEDIA_ID)
                        .from(USER_SEEN_MEDIA)
                        .where(USER_SEEN_MEDIA.USER_ID.eq(userId))
                        .fetchOne(USER_SEEN_MEDIA.MEDIA_ID))
                        .isEqualTo(migratedMediaId);
                assertThat(dsl.select(USERS.LAST_GENERATED_MEDIA_ID)
                        .from(USERS)
                        .where(USERS.ID.eq(userId))
                        .fetchOne(USERS.LAST_GENERATED_MEDIA_ID))
                        .isNull();
            }
        }
    }
}
