package com.imdbselector.infrastructure.adapter.out.persistence;

import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
abstract class PostgresTestBase {
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("imdbselector_test")
            .withUsername("imdb")
            .withPassword("imdb");

    protected static HikariDataSource dataSource;
    protected static JooqTransactionManager txManager;
    protected static DSLContext dsl;

    @BeforeAll
    static void startDatabase() {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
        if (dataSource == null) {
            dataSource = DatabaseConfig.createDataSource(
                    POSTGRES.getJdbcUrl(),
                    POSTGRES.getUsername(),
                    POSTGRES.getPassword()
            );
            DatabaseConfig.migrate(dataSource);
            txManager = new JooqTransactionManager(dataSource);
            dsl = DatabaseConfig.createDsl(txManager);
        }
    }

    @BeforeEach
    void cleanTables() {
        dsl.execute("TRUNCATE TABLE catalog_sync_state, watchlist_subscriptions, watchlist_items, user_seen_media, watchlists, users, media_item_genres, media_items RESTART IDENTITY CASCADE");
    }
}
