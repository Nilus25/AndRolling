package com.imdbselector.infrastructure.adapter.out.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DefaultConfiguration;

public final class DatabaseConfig {

    private DatabaseConfig() {
    }

    public static HikariDataSource createDataSource(String jdbcUrl, String username, String password) {
        return createDataSource(
                jdbcUrl,
                username,
                password,
                "imdbselector-pool",
                10,
                10_000L,
                300_000L,
                1_800_000L,
                30_000L
        );
    }

    public static HikariDataSource createDataSource(
            String jdbcUrl,
            String username,
            String password,
            String poolName,
            int maximumPoolSize,
            long connectionTimeoutMs,
            long idleTimeoutMs,
            long maxLifetimeMs,
            long leakDetectionThresholdMs
    ) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(poolName);
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(maximumPoolSize);
        config.setConnectionTimeout(connectionTimeoutMs);
        config.setIdleTimeout(idleTimeoutMs);
        config.setMaxLifetime(maxLifetimeMs);
        config.setLeakDetectionThreshold(leakDetectionThresholdMs);
        return new HikariDataSource(config);
    }

    public static void migrate(HikariDataSource dataSource) {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    public static DSLContext createDsl(JooqTransactionManager txManager) {
        DefaultConfiguration config = new DefaultConfiguration();
        config.setSQLDialect(SQLDialect.POSTGRES);
        config.setConnectionProvider(txManager.connectionProvider());
        config.setTransactionProvider(txManager);
        return DSL.using(config);
    }
}
