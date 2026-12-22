package com.imdbselector.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.imdbselector.application.usecase.user.LetterboxdImportJobRegistry;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.HttpObservability;
import com.imdbselector.infrastructure.adapter.in.http.SecurityHeaders;
import com.imdbselector.infrastructure.adapter.in.http.UserController;
import com.imdbselector.infrastructure.adapter.in.scheduler.CatalogSyncScheduler;
import com.imdbselector.infrastructure.adapter.in.scheduler.TelemetryRetentionScheduler;
import com.imdbselector.infrastructure.adapter.in.scheduler.WatchlistPurgeScheduler;
import com.imdbselector.infrastructure.adapter.out.persistence.DatabaseConfig;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTransactionManager;
import com.zaxxer.hikari.HikariDataSource;
import io.javalin.Javalin;
import io.javalin.config.SizeUnit;
import io.javalin.json.JavalinJackson;
import org.jooq.DSLContext;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

public final class AppAssembler implements AutoCloseable {
    private final HikariDataSource dataSource;
    private final CatalogSyncScheduler catalogSyncScheduler;
    private final TelemetryRetentionScheduler telemetryRetentionScheduler;
    private final WatchlistPurgeScheduler watchlistPurgeScheduler;
    private final LetterboxdImportJobRegistry letterboxdImportJobRegistry;
    private final Javalin javalin;

    public AppAssembler(AppConfig config) {
        this(
                createPoolDataSource(Objects.requireNonNull(config, "config must not be null")),
                SecuritySettings.fromConfig(config.security()),
                CatalogSettings.fromConfig(config.catalog()),
                SeoSettings.fromConfig(config.seo(), SecuritySettings.fromConfig(config.security()))
        );
    }

    public AppAssembler(String jdbcUrl, String dbUser, String dbPassword, String allowedOrigin) {
        this(jdbcUrl, dbUser, dbPassword, SecuritySettings.fromEnv(System.getenv(), allowedOrigin));
    }

    public AppAssembler(String jdbcUrl, String dbUser, String dbPassword, SecuritySettings settings) {
        this(
                DatabaseConfig.createDataSource(jdbcUrl, dbUser, dbPassword),
                Objects.requireNonNull(settings, "settings must not be null"),
                CatalogSettings.disabled(),
                SeoSettings.fromEnv(System.getenv(), settings)
        );
    }

    private AppAssembler(
            HikariDataSource dataSource,
            SecuritySettings settings,
            CatalogSettings catalogSettings,
            SeoSettings seoSettings
    ) {
        this.dataSource = dataSource;
        DatabaseConfig.migrate(this.dataSource);

        JooqTransactionManager txManager = new JooqTransactionManager(this.dataSource);
        DSLContext dsl = DatabaseConfig.createDsl(txManager);
        Clock clock = Clock.systemUTC();

        InfrastructureModule infra = InfrastructureModule.create(dsl, txManager, settings, catalogSettings, seoSettings, clock);
        AuthAndUserModule authAndUser = AuthAndUserModule.create(infra);
        WatchlistModule watchlists = WatchlistModule.create(infra);
        SocialModule social = SocialModule.create(infra);
        CatalogAndSeoModule catalogAndSeo = CatalogAndSeoModule.create(infra, watchlists.listReferenceResolver());
        CommunityTagModule communityTags = CommunityTagModule.create(infra);
        RoomModule rooms = RoomModule.create(infra, catalogAndSeo);
        AdminAndTelemetryModule adminAndTelemetry = AdminAndTelemetryModule.create(
                infra, authAndUser, watchlists, catalogAndSeo, rooms);

        if (settings.seedOfficialWatchlists()) {
            watchlists.seedOfficialWatchlists().execute();
        }
        this.letterboxdImportJobRegistry = infra.letterboxdImportJobRegistry();
        this.catalogSyncScheduler = new CatalogSyncScheduler(
                catalogAndSeo.syncMediaCatalog(),
                catalogSettings.syncEnabled(),
                catalogSettings.tmdbSyncEnabled() && !catalogSettings.tmdbAccessToken().isBlank(),
                Duration.ofSeconds(catalogSettings.effectiveTmdbIntervalSeconds()),
                catalogSettings.enableOmdb() && !catalogSettings.omdbApiKey().isBlank(),
                catalogSettings.omdbSyncIntervalMinutes()
        );
        this.telemetryRetentionScheduler = new TelemetryRetentionScheduler(adminAndTelemetry.pruneTelemetry(), true);
        this.watchlistPurgeScheduler = new WatchlistPurgeScheduler(watchlists.purgeDeletedWatchlists(), true);
        this.javalin = configureHttpServer(
                dsl, settings, clock, authAndUser, watchlists, social, rooms, catalogAndSeo, communityTags, adminAndTelemetry);
    }

    private static HikariDataSource createPoolDataSource(AppConfig config) {
        AppConfig.DatabaseConfigProps db = config.database();
        AppConfig.PoolConfig pool = db.pool();
        return DatabaseConfig.createDataSource(
                db.url(),
                db.user(),
                db.password(),
                pool.name(),
                pool.maximumPoolSize(),
                pool.connectionTimeoutMs(),
                pool.idleTimeoutMs(),
                pool.maxLifetimeMs(),
                pool.leakDetectionThresholdMs()
        );
    }

    private static Javalin configureHttpServer(
            DSLContext dsl,
            SecuritySettings settings,
            Clock clock,
            AuthAndUserModule authAndUser,
            WatchlistModule watchlists,
            SocialModule social,
            RoomModule rooms,
            CatalogAndSeoModule catalogAndSeo,
            CommunityTagModule communityTags,
            AdminAndTelemetryModule adminAndTelemetry
    ) {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        long multipartLimit = Math.max(settings.maxUploadBytes(), UserController.DEFAULT_MAX_LETTERBOXD_ZIP_BYTES);
        Javalin app = Javalin.create(config -> {
            config.http.defaultContentType = "application/json";
            config.http.maxRequestSize = multipartLimit;
            config.jetty.multipartConfig.maxFileSize(multipartLimit, SizeUnit.BYTES);
            config.jetty.multipartConfig.maxTotalRequestSize(multipartLimit, SizeUnit.BYTES);
            config.jsonMapper(new JavalinJackson(mapper, false));
            config.bundledPlugins.enableCors(cors -> cors.addRule(rule -> {
                rule.allowCredentials = true;
                if ("*".equals(settings.corsOrigin())) {
                    rule.reflectClientOrigin = true;
                } else {
                    rule.allowHost(settings.corsOrigin());
                }
            }));
        });

        HttpObservability.register(app);
        SecurityHeaders.register(app);
        HttpRateLimiters.register(app, settings, clock);

        app.get("/api/health", ctx -> {
            try {
                dsl.selectOne().queryTimeout(2).execute();
                ctx.json(Map.of("status", "UP", "db", "UP"));
            } catch (RuntimeException ex) {
                ctx.status(503).json(Map.of("status", "DOWN", "db", "DOWN"));
            }
        });

        AuthRequestContext authContext = new AuthRequestContext(authAndUser.authenticateToken(), settings.cookieSecure());
        authAndUser.registerRoutes(app, authContext, settings, clock);
        social.registerRoutes(app, authContext);
        rooms.registerRoutes(app, authContext, catalogAndSeo);
        watchlists.registerRoutes(app, authContext, settings, catalogAndSeo, social);
        catalogAndSeo.registerRoutes(app, authContext, watchlists);
        communityTags.registerRoutes(app, authContext);
        adminAndTelemetry.registerRoutes(app, authContext, settings);
        return app;
    }

    public Javalin javalin() {
        return javalin;
    }

    @Override
    public void close() {
        letterboxdImportJobRegistry.close();
        catalogSyncScheduler.close();
        telemetryRetentionScheduler.close();
        watchlistPurgeScheduler.close();
        javalin.stop();
        dataSource.close();
    }
}
