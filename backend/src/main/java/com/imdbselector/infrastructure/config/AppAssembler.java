package com.imdbselector.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.imdbselector.application.usecase.admin.AddCuratedTagAdminUseCase;
import com.imdbselector.application.usecase.admin.CreateOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.DeleteOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.DeleteUserAdminUseCase;
import com.imdbselector.application.usecase.admin.GetAdminOverviewUseCase;
import com.imdbselector.application.usecase.admin.ListCuratedTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListOfficialWatchlistsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListUsersAdminUseCase;
import com.imdbselector.application.usecase.admin.PreviewOfficialWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.admin.RenameOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.ReseedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.admin.ResetUserPasswordAdminUseCase;
import com.imdbselector.application.usecase.admin.SetOfficialWatchlistTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.SetTagCuratedAdminUseCase;
import com.imdbselector.application.usecase.admin.TriggerCatalogSyncAdminUseCase;
import com.imdbselector.application.usecase.admin.UpdateOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.UpdateUserRoleAdminUseCase;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.application.usecase.catalog.BrowseMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.catalog.ListWatchProvidersUseCase;
import com.imdbselector.application.usecase.catalog.ResolveTmdbMediaUseCase;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.seo.GetSitemapUseCase;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase;
import com.imdbselector.application.usecase.telemetry.GetTelemetrySummaryUseCase;
import com.imdbselector.application.usecase.telemetry.PruneTelemetryUseCase;
import com.imdbselector.application.usecase.telemetry.RecordTelemetryEventUseCase;
import com.imdbselector.application.usecase.telemetry.RecordWebVitalUseCase;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.application.usecase.user.CreateReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteReviewUseCase;
import com.imdbselector.application.usecase.user.DeleteUserRatingUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetMediaReviewsUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportLetterboxdArchiveUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.LetterboxdImportJobRegistry;
import com.imdbselector.application.usecase.user.ListUserReviewsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateReviewUseCase;
import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.CreateEmptyWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistImportUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.RemoveWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.RenameWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RestoreWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SearchPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SyncMediaWatchlistMembershipUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.infrastructure.adapter.in.http.AdminController;
import com.imdbselector.infrastructure.adapter.in.http.AuthController;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.HttpObservability;
import com.imdbselector.infrastructure.adapter.in.http.MediaController;
import com.imdbselector.infrastructure.adapter.in.http.RateLimitFilter;
import com.imdbselector.infrastructure.adapter.in.http.ReviewController;
import com.imdbselector.infrastructure.adapter.in.http.SecurityHeaders;
import com.imdbselector.infrastructure.adapter.in.http.SelectionController;
import com.imdbselector.infrastructure.adapter.in.http.SeoController;
import com.imdbselector.infrastructure.adapter.in.http.TelemetryController;
import com.imdbselector.infrastructure.adapter.in.http.UserController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistBrowseController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistCrudController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistLibraryController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistOperationsController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistSharingController;
import com.imdbselector.infrastructure.adapter.in.scheduler.CatalogSyncScheduler;
import com.imdbselector.infrastructure.adapter.in.scheduler.TelemetryRetentionScheduler;
import com.imdbselector.infrastructure.adapter.in.scheduler.WatchlistPurgeScheduler;
import com.imdbselector.infrastructure.adapter.out.catalog.CompositeMediaCatalogAdapter;
import com.imdbselector.infrastructure.adapter.out.catalog.HttpLetterboxdLinkResolver;
import com.imdbselector.infrastructure.adapter.out.catalog.OmdbCatalogClient;
import com.imdbselector.infrastructure.adapter.out.catalog.TmdbCatalogClient;
import com.imdbselector.infrastructure.adapter.out.csv.ClasspathOfficialCatalogSource;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.infrastructure.adapter.out.csv.ZipLetterboxdArchiveParser;
import com.imdbselector.infrastructure.adapter.out.persistence.DatabaseConfig;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogEnrichmentReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogEnrichmentRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSearchReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSeoReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSyncStateRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqMediaFilterLookupAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqMediaItemRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqPublicWatchlistSearchAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqReviewRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTelemetryRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTransactionManager;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqUserRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqUserTagVoteRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqVirtualWatchlistReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistPinRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistQueryAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistSubscriptionRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistTagRepository;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.zaxxer.hikari.HikariDataSource;
import io.javalin.Javalin;
import io.javalin.config.SizeUnit;
import io.javalin.json.JavalinJackson;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class AppAssembler implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(AppAssembler.class);
    private final HikariDataSource dataSource;
    private final CatalogSyncScheduler catalogSyncScheduler;
    private final TelemetryRetentionScheduler telemetryRetentionScheduler;
    private final WatchlistPurgeScheduler watchlistPurgeScheduler;
    private final LetterboxdImportJobRegistry letterboxdImportJobRegistry;
    private final Javalin javalin;

    public AppAssembler(AppConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        AppConfig.DatabaseConfigProps db = config.database();
        AppConfig.PoolConfig pool = db.pool();
        SecuritySettings settings = SecuritySettings.fromConfig(config.security());
        CatalogSettings catalogSettings = CatalogSettings.fromConfig(config.catalog());
        SeoSettings seoSettings = SeoSettings.fromConfig(config.seo(), settings);
        this.dataSource = DatabaseConfig.createDataSource(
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
        DatabaseConfig.migrate(this.dataSource);

        JooqTransactionManager txManager = new JooqTransactionManager(this.dataSource);
        DSLContext dsl = DatabaseConfig.createDsl(txManager);
        Clock clock = Clock.systemUTC();

        UseCases useCases = createUseCases(dsl, txManager, settings, catalogSettings, seoSettings, clock);
        if (settings.seedOfficialWatchlists()) {
            useCases.seedOfficialWatchlists().execute();
        }
        this.letterboxdImportJobRegistry = useCases.letterboxdImportJobRegistry();
        this.catalogSyncScheduler = new CatalogSyncScheduler(
                useCases.syncMediaCatalog(),
                catalogSettings.syncEnabled(),
                catalogSettings.tmdbSyncEnabled() && !catalogSettings.tmdbAccessToken().isBlank(),
                Duration.ofSeconds(catalogSettings.effectiveTmdbIntervalSeconds()),
                catalogSettings.enableOmdb() && !catalogSettings.omdbApiKey().isBlank(),
                catalogSettings.omdbSyncIntervalMinutes()
        );
        this.telemetryRetentionScheduler = new TelemetryRetentionScheduler(useCases.pruneTelemetry(), true);
        this.watchlistPurgeScheduler = new WatchlistPurgeScheduler(useCases.purgeDeletedWatchlists(), true);
        this.javalin = configureHttpServer(dsl, settings, clock, useCases);
    }

    public AppAssembler(String jdbcUrl, String dbUser, String dbPassword, String allowedOrigin) {
        this(jdbcUrl, dbUser, dbPassword, SecuritySettings.fromEnv(System.getenv(), allowedOrigin));
    }

    public AppAssembler(String jdbcUrl, String dbUser, String dbPassword, SecuritySettings settings) {
        Objects.requireNonNull(settings, "settings must not be null");
        CatalogSettings catalogSettings = CatalogSettings.disabled();
        SeoSettings seoSettings = SeoSettings.fromEnv(System.getenv(), settings);
        this.dataSource = DatabaseConfig.createDataSource(jdbcUrl, dbUser, dbPassword);
        DatabaseConfig.migrate(this.dataSource);

        JooqTransactionManager txManager = new JooqTransactionManager(this.dataSource);
        DSLContext dsl = DatabaseConfig.createDsl(txManager);
        Clock clock = Clock.systemUTC();

        UseCases useCases = createUseCases(dsl, txManager, settings, catalogSettings, seoSettings, clock);
        if (settings.seedOfficialWatchlists()) {
            useCases.seedOfficialWatchlists().execute();
        }
        this.letterboxdImportJobRegistry = useCases.letterboxdImportJobRegistry();
        this.catalogSyncScheduler = new CatalogSyncScheduler(
                useCases.syncMediaCatalog(),
                catalogSettings.syncEnabled(),
                catalogSettings.tmdbSyncEnabled() && !catalogSettings.tmdbAccessToken().isBlank(),
                Duration.ofSeconds(catalogSettings.effectiveTmdbIntervalSeconds()),
                catalogSettings.enableOmdb() && !catalogSettings.omdbApiKey().isBlank(),
                catalogSettings.omdbSyncIntervalMinutes()
        );
        this.telemetryRetentionScheduler = new TelemetryRetentionScheduler(useCases.pruneTelemetry(), true);
        this.watchlistPurgeScheduler = new WatchlistPurgeScheduler(useCases.purgeDeletedWatchlists(), true);
        this.javalin = configureHttpServer(dsl, settings, clock, useCases);
    }

    private static UseCases createUseCases(
            DSLContext dsl,
            JooqTransactionManager txManager,
            SecuritySettings settings,
            CatalogSettings catalogSettings,
            SeoSettings seoSettings,
            Clock clock
    ) {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqCatalogEnrichmentRepository enrichmentRepo = new JooqCatalogEnrichmentRepository(dsl, clock);
        JooqCatalogEnrichmentReadAdapter enrichmentReadAdapter = new JooqCatalogEnrichmentReadAdapter(dsl, mediaRepo);
        JooqCatalogSearchReadAdapter catalogSearchReadAdapter = new JooqCatalogSearchReadAdapter(dsl);
        JooqCatalogSeoReadAdapter catalogSeoReadAdapter = new JooqCatalogSeoReadAdapter(dsl);
        JooqCatalogSyncStateRepository syncStateRepo = new JooqCatalogSyncStateRepository(dsl);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);
        JooqWatchlistSubscriptionRepository subscriptionRepo = new JooqWatchlistSubscriptionRepository(dsl, clock);
        JooqWatchlistPinRepository pinRepo = new JooqWatchlistPinRepository(dsl);
        JooqWatchlistTagRepository tagRepo = new JooqWatchlistTagRepository(dsl);
        JooqPublicWatchlistSearchAdapter publicSearchAdapter = new JooqPublicWatchlistSearchAdapter(dsl, tagRepo);
        JooqVirtualWatchlistReadAdapter virtualReadAdapter = new JooqVirtualWatchlistReadAdapter(dsl);
        JooqMediaFilterLookupAdapter mediaFilterLookupAdapter = new JooqMediaFilterLookupAdapter(dsl);
        JooqWatchlistQueryAdapter watchlistQueryAdapter = new JooqWatchlistQueryAdapter(dsl, mediaFilterLookupAdapter);
        JooqTelemetryRepository telemetryRepo = new JooqTelemetryRepository(dsl);
        JooqReviewRepository reviewRepo = new JooqReviewRepository(dsl);
        JooqUserTagVoteRepository tagVoteRepo = new JooqUserTagVoteRepository(dsl);
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        OpenCsvWatchlistWriter csvWriter = new OpenCsvWatchlistWriter(clock, catalogSettings.scoreSource());
        ClasspathOfficialCatalogSource officialCatalogSource = new ClasspathOfficialCatalogSource();

        ObjectMapper httpJsonMapper = new ObjectMapper();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        TmdbCatalogClient tmdbClient = new TmdbCatalogClient(
                httpClient,
                httpJsonMapper,
                clock,
                catalogSettings.tmdbBaseUrl(),
                catalogSettings.tmdbAccessToken(),
                catalogSettings.watchRegions()
        );
        OmdbCatalogClient omdbClient = new OmdbCatalogClient(
                httpClient,
                httpJsonMapper,
                clock,
                catalogSettings.omdbBaseUrl(),
                catalogSettings.omdbApiKey(),
                catalogSettings.enableOmdb(),
                catalogSettings.omdbDailyBudget()
        );
        CompositeMediaCatalogAdapter catalogLookup = new CompositeMediaCatalogAdapter(tmdbClient, omdbClient);
        boolean externalCatalogConfigured = tmdbClient.isConfigured() || omdbClient.isConfigured();

        SyncMediaCatalogUseCase syncMediaCatalogUseCase = new SyncMediaCatalogUseCase(
                mediaRepo,
                catalogLookup,
                syncStateRepo,
                enrichmentRepo,
                clock,
                catalogSettings.syncMaxItems(),
                catalogSettings.discoveryMinVotes(),
                catalogSettings.tmdbBatchSize()
        );

        BcryptPasswordHasher passwordHasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(settings.jwtSecret(), clock, Duration.ofDays(14));
        CinemaRoulette roulette = new CinemaRoulette();
        GetWatchlistItemsUseCase getWatchlistItems = new GetWatchlistItemsUseCase(
                watchlistRepo,
                subscriptionRepo,
                mediaRepo,
                userRepo,
                reviewRepo,
                virtualReadAdapter,
                mediaFilterLookupAdapter,
                watchlistQueryAdapter,
                catalogSearchReadAdapter,
                catalogSettings.defaultWatchRegion(),
                catalogSettings.scoreSource());
        DeleteUserUseCase deleteUserUseCase = new DeleteUserUseCase(
                userRepo, watchlistRepo, subscriptionRepo, reviewRepo, txManager);
        SeedOfficialWatchlistsUseCase seedOfficialWatchlistsUseCase = new SeedOfficialWatchlistsUseCase(
                userRepo,
                watchlistRepo,
                mediaRepo,
                csvParser,
                officialCatalogSource,
                catalogLookup,
                externalCatalogConfigured,
                txManager,
                clock
        );

        RegionCode defaultWatchRegion = catalogSettings.watchRegions().stream()
                .findFirst()
                .map(RegionCode::of)
                .orElseGet(() -> RegionCode.of("ES"));

        GetMediaDetailsUseCase getMediaDetailsUseCase = new GetMediaDetailsUseCase(
                enrichmentReadAdapter, userRepo, reviewRepo, catalogSearchReadAdapter, defaultWatchRegion);
        BrowseMediaCatalogUseCase browseMediaCatalogUseCase = new BrowseMediaCatalogUseCase(
                catalogSearchReadAdapter, userRepo, defaultWatchRegion, catalogSettings.scoreSource());
        SearchMediaCatalogUseCase searchMediaCatalogUseCase = new SearchMediaCatalogUseCase(
                catalogSearchReadAdapter, catalogLookup, userRepo, defaultWatchRegion, catalogSettings.scoreSource());
        ResolveTmdbMediaUseCase resolveTmdbMediaUseCase = new ResolveTmdbMediaUseCase(
                mediaRepo, catalogLookup, enrichmentRepo, getMediaDetailsUseCase, txManager, clock);
        CreateEmptyWatchlistUseCase createEmptyWatchlistUseCase = new CreateEmptyWatchlistUseCase(
                watchlistRepo, txManager, clock);
        AddWatchlistItemUseCase addWatchlistItemUseCase = new AddWatchlistItemUseCase(
                watchlistRepo, mediaRepo, txManager, clock);
        RemoveWatchlistItemUseCase removeWatchlistItemUseCase = new RemoveWatchlistItemUseCase(
                watchlistRepo, txManager, clock);
        SyncMediaWatchlistMembershipUseCase syncMediaWatchlistsUseCase = new SyncMediaWatchlistMembershipUseCase(
                watchlistRepo, mediaRepo, txManager, clock);
        PreviewWatchlistOperationUseCase previewWatchlistOperationUseCase = new PreviewWatchlistOperationUseCase(
                watchlistRepo,
                subscriptionRepo,
                virtualReadAdapter,
                watchlistQueryAdapter,
                mediaRepo,
                userRepo,
                reviewRepo,
                mediaFilterLookupAdapter,
                catalogSettings.defaultWatchRegion(),
                catalogSettings.scoreSource()
        );
        ExecuteWatchlistOperationUseCase executeWatchlistOperationUseCase = new ExecuteWatchlistOperationUseCase(
                watchlistRepo,
                subscriptionRepo,
                virtualReadAdapter,
                watchlistQueryAdapter,
                mediaRepo,
                userRepo,
                reviewRepo,
                mediaFilterLookupAdapter,
                txManager,
                clock,
                catalogSettings.defaultWatchRegion(),
                catalogSettings.scoreSource()
        );
        BatchAddWatchlistItemsUseCase batchAddWatchlistItemsUseCase = new BatchAddWatchlistItemsUseCase(
                watchlistRepo, mediaRepo, txManager, clock);
        BatchRemoveWatchlistItemsUseCase batchRemoveWatchlistItemsUseCase = new BatchRemoveWatchlistItemsUseCase(
                watchlistRepo, txManager, clock);
        LetterboxdImportJobRegistry letterboxdImportJobRegistry = new LetterboxdImportJobRegistry(
                clock,
                (jobId, failure) -> log.error("Letterboxd import job {} failed unexpectedly", jobId, failure)
        );
        ZipLetterboxdArchiveParser letterboxdArchiveParser = new ZipLetterboxdArchiveParser();
        HttpLetterboxdLinkResolver letterboxdLinkResolver = new HttpLetterboxdLinkResolver();
        int maxLetterboxdTmdbLookups = resolvePositiveEnvInt(
                "LETTERBOXD_MAX_TMDB_LOOKUPS", ImportLetterboxdArchiveUseCase.DEFAULT_MAX_TMDB_LOOKUPS);
        int maxLetterboxdBoxdItLookups = resolveNonNegativeEnvInt(
                "LETTERBOXD_MAX_BOXDIT_LOOKUPS", ImportLetterboxdArchiveUseCase.DEFAULT_MAX_BOXDIT_LOOKUPS);
        ImportLetterboxdArchiveUseCase importLetterboxdArchiveUseCase = new ImportLetterboxdArchiveUseCase(
                userRepo,
                mediaRepo,
                enrichmentRepo,
                reviewRepo,
                watchlistRepo,
                tagRepo,
                letterboxdArchiveParser,
                catalogLookup,
                letterboxdLinkResolver,
                txManager,
                letterboxdImportJobRegistry,
                clock,
                maxLetterboxdTmdbLookups,
                maxLetterboxdBoxdItLookups,
                ImportLetterboxdArchiveUseCase.DEFAULT_TMDB_PER_SECOND,
                ImportLetterboxdArchiveUseCase.DEFAULT_BOXDIT_PER_SECOND
        );

        return new UseCases(
                new RegisterUserUseCase(userRepo, passwordHasher, tokenPort, txManager, clock),
                new LoginUserUseCase(userRepo, passwordHasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new AuthenticateTokenUseCase(tokenPort, userRepo),
                new ChangePasswordUseCase(userRepo, passwordHasher, tokenPort, txManager),
                new GetUserDetailsUseCase(userRepo, mediaRepo),
                new ExportUserDataUseCase(
                        userRepo, watchlistRepo, subscriptionRepo, mediaRepo, reviewRepo, pinRepo, tagRepo, tagVoteRepo, clock),
                new ImportUserDataUseCase(
                        userRepo,
                        watchlistRepo,
                        subscriptionRepo,
                        pinRepo,
                        tagRepo,
                        reviewRepo,
                        tagVoteRepo,
                        mediaRepo,
                        externalCatalogConfigured ? catalogLookup : null,
                        txManager,
                        clock
                ),
                new ImportImdbRatingsUseCase(
                        userRepo,
                        mediaRepo,
                        reviewRepo,
                        csvParser,
                        catalogLookup,
                        enrichmentRepo,
                        txManager,
                        clock
                ),
                importLetterboxdArchiveUseCase,
                letterboxdImportJobRegistry,
                new UpdateQueryFlavorUseCase(userRepo, txManager),
                deleteUserUseCase,
                new MarkMediaSeenUseCase(userRepo, mediaRepo, txManager, clock),
                new UnmarkMediaSeenUseCase(userRepo, txManager),
                new StartMediaProgressUseCase(userRepo, mediaRepo, txManager, clock),
                new ClearMediaProgressUseCase(userRepo, txManager),
                new UpdateUserPreferencesUseCase(userRepo),
                new UpdateUserSubscriptionsUseCase(userRepo),
                new CreateReviewUseCase(reviewRepo, userRepo, mediaRepo, txManager, clock),
                new UpdateReviewUseCase(reviewRepo, txManager, clock),
                new DeleteReviewUseCase(reviewRepo, txManager, clock),
                new DeleteUserRatingUseCase(reviewRepo, txManager),
                new GetMediaReviewsUseCase(reviewRepo, mediaRepo),
                new ListUserReviewsUseCase(reviewRepo),
                new ImportWatchlistUseCase(
                        watchlistRepo, mediaRepo, csvParser, catalogLookup, enrichmentRepo, userRepo, reviewRepo, txManager, clock),
                new PreviewWatchlistImportUseCase(userRepo, mediaRepo, reviewRepo, csvParser, clock),
                new PreviewWatchlistUpdateUseCase(watchlistRepo, mediaRepo, csvParser, catalogLookup),
                new UpdateWatchlistUseCase(
                        watchlistRepo, mediaRepo, userRepo, reviewRepo, csvParser, catalogLookup, enrichmentRepo, txManager, clock),
                new DeleteWatchlistUseCase(watchlistRepo, subscriptionRepo, txManager, clock),
                new ChangeWatchlistVisibilityUseCase(watchlistRepo, txManager, clock),
                new ListAccessibleWatchlistsUseCase(watchlistRepo, subscriptionRepo, userRepo, pinRepo, tagRepo),
                new ListPublicWatchlistsUseCase(watchlistRepo, userRepo, tagRepo),
                new GetWatchlistLibraryUseCase(watchlistRepo, subscriptionRepo, pinRepo, tagRepo, virtualReadAdapter, userRepo),
                new SearchPublicWatchlistsUseCase(publicSearchAdapter),
                new RenameWatchlistUseCase(watchlistRepo, pinRepo, tagRepo, userRepo, txManager, clock),
                new RestoreWatchlistUseCase(watchlistRepo, pinRepo, tagRepo, userRepo, txManager, clock),
                new CloneWatchlistUseCase(watchlistRepo, subscriptionRepo, virtualReadAdapter, userRepo, txManager, clock),
                new PinWatchlistUseCase(watchlistRepo, subscriptionRepo, pinRepo, txManager, clock),
                new SetWatchlistTagsUseCase(watchlistRepo, tagRepo, txManager),
                new PurgeDeletedWatchlistsUseCase(
                        watchlistRepo, subscriptionRepo, pinRepo, tagRepo, txManager, clock,
                        Duration.ofDays(resolveRetentionDays())),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, csvWriter),
                new GetFilterMetadataUseCase(mediaRepo, mediaFilterLookupAdapter),
                new ListWatchProvidersUseCase(mediaFilterLookupAdapter, catalogSettings.featuredWatchProviders()),
                new SubscribeWatchlistUseCase(watchlistRepo, subscriptionRepo),
                new UnsubscribeWatchlistUseCase(subscriptionRepo),
                new SelectRandomMediaUseCase(
                        watchlistRepo,
                        subscriptionRepo,
                        mediaRepo,
                        userRepo,
                        reviewRepo,
                        virtualReadAdapter,
                        mediaFilterLookupAdapter,
                        catalogSettings.defaultWatchRegion(),
                        txManager,
                        roulette,
                        clock,
                        catalogSettings.scoreSource()
                ),
                seedOfficialWatchlistsUseCase,
                syncMediaCatalogUseCase,
                new GetAdminOverviewUseCase(userRepo, watchlistRepo, mediaRepo),
                new ListUsersAdminUseCase(userRepo),
                new UpdateUserRoleAdminUseCase(userRepo, txManager),
                new ResetUserPasswordAdminUseCase(userRepo, passwordHasher, txManager),
                new DeleteUserAdminUseCase(userRepo, deleteUserUseCase, txManager),
                new ListOfficialWatchlistsAdminUseCase(userRepo, watchlistRepo, tagRepo),
                new CreateOfficialWatchlistUseCase(userRepo, watchlistRepo, mediaRepo, csvParser, catalogLookup, txManager, clock),
                new PreviewOfficialWatchlistUpdateUseCase(userRepo, watchlistRepo, mediaRepo, csvParser, catalogLookup),
                new UpdateOfficialWatchlistUseCase(userRepo, watchlistRepo, mediaRepo, csvParser, catalogLookup, txManager, clock),
                new RenameOfficialWatchlistUseCase(userRepo, watchlistRepo, txManager, clock),
                new SetOfficialWatchlistTagsAdminUseCase(userRepo, watchlistRepo, tagRepo, txManager),
                new ListCuratedTagsAdminUseCase(userRepo, tagRepo),
                new AddCuratedTagAdminUseCase(userRepo, tagRepo, txManager),
                new SetTagCuratedAdminUseCase(userRepo, tagRepo, txManager),
                new DeleteOfficialWatchlistUseCase(userRepo, watchlistRepo, subscriptionRepo, txManager),
                new ReseedOfficialWatchlistsUseCase(userRepo, seedOfficialWatchlistsUseCase),
                new TriggerCatalogSyncAdminUseCase(userRepo, syncMediaCatalogUseCase),
                new RecordTelemetryEventUseCase(telemetryRepo, clock),
                new RecordWebVitalUseCase(telemetryRepo, clock),
                new GetTelemetrySummaryUseCase(userRepo, telemetryRepo, clock),
                new PruneTelemetryUseCase(telemetryRepo, clock),
                getMediaDetailsUseCase,
                browseMediaCatalogUseCase,
                searchMediaCatalogUseCase,
                resolveTmdbMediaUseCase,
                createEmptyWatchlistUseCase,
                addWatchlistItemUseCase,
                removeWatchlistItemUseCase,
                syncMediaWatchlistsUseCase,
                previewWatchlistOperationUseCase,
                executeWatchlistOperationUseCase,
                batchAddWatchlistItemsUseCase,
                batchRemoveWatchlistItemsUseCase,
                new GetSitemapUseCase(catalogSeoReadAdapter, seoSettings.publicSiteUrl(), seoSettings.noIndex()),
                new RenderPublicSeoPageUseCase(
                        enrichmentReadAdapter,
                        catalogSeoReadAdapter,
                        seoSettings.publicSiteUrl(),
                        seoSettings.noIndex(),
                        catalogSettings.defaultWatchRegion()
                ),
                catalogSettings.scoreSource()
        );
    }

    private static Javalin configureHttpServer(
            DSLContext dsl,
            SecuritySettings settings,
            Clock clock,
            UseCases useCases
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

        RateLimitFilter authRateLimiter = new RateLimitFilter(
                10, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS);
        authRateLimiter.register(app, "/api/auth/login", "/api/auth/register", "/api/auth/password");

        RateLimitFilter subscribeRateLimiter = new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS);
        subscribeRateLimiter.register(app, "/api/watchlists/subscribe");

        RateLimitFilter publicBrowseRateLimiter = new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET"));
        publicBrowseRateLimiter.register(
                app,
                "/api/watchlists/public",
                "/api/watchlists/public/search",
                "/api/tags/watchlist",
                "/api/watchlists/{watchlistId}/items",
                "/api/media/{mediaId}/details");

        RateLimitFilter libraryWriteRateLimiter = new RateLimitFilter(
                30, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST", "PUT", "PATCH", "DELETE"));
        libraryWriteRateLimiter.register(
                app,
                "/api/watchlists/{watchlistId}",
                "/api/watchlists/{watchlistId}/visibility",
                "/api/watchlists/{watchlistId}/subscribe",
                "/api/watchlists/{watchlistId}/clone",
                "/api/watchlists/{watchlistId}/pin",
                "/api/watchlists/{watchlistId}/tags",
                "/api/watchlists/{watchlistId}/restore",
                "/api/watchlists/empty",
                "/api/watchlists/{watchlistId}/items",
                "/api/watchlists/{watchlistId}/items/{mediaId}",
                "/api/watchlists/{watchlistId}/items/batch-add",
                "/api/watchlists/{watchlistId}/items/batch-remove",
                "/api/watchlists/operations/preview",
                "/api/media/{mediaId}/watchlists");

        RateLimitFilter watchlistOpsApplyRateLimiter = new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST"));
        watchlistOpsApplyRateLimiter.register(app, "/api/watchlists/operations/apply");

        RateLimitFilter catalogSearchRateLimiter = new RateLimitFilter(
                40, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET"));
        catalogSearchRateLimiter.register(app, "/api/media/search", "/api/media/catalog");

        RateLimitFilter resolveTmdbRateLimiter = new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST"));
        resolveTmdbRateLimiter.register(app, "/api/media/resolve-tmdb");

        RateLimitFilter selectRateLimiter = new RateLimitFilter(
                30, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST"));
        selectRateLimiter.register(app, "/api/watchlists/{watchlistId}/select");

        RateLimitFilter exportRateLimiter = new RateLimitFilter(
                20, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET"));
        exportRateLimiter.register(app, "/api/watchlists/{watchlistId}/export", "/api/users/me/export");

        RateLimitFilter backupImportRateLimiter = new RateLimitFilter(
                10, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST", "PUT"));
        backupImportRateLimiter.register(
                app,
                "/api/users/me/import",
                "/api/users/me/import/preview",
                "/api/users/me/import/imdb-ratings",
                "/api/users/me/import/imdb-ratings/preview",
                "/api/users/me/import/letterboxd",
                "/api/users/me/import/letterboxd/preview",
                "/api/watchlists/import/preview",
                "/api/watchlists",
                "/api/watchlists/{watchlistId}/import/preview",
                "/api/watchlists/{watchlistId}/import");

        RateLimitFilter adminRateLimiter = new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        adminRateLimiter.register(app, "/api/admin/*");

        RateLimitFilter telemetryRateLimiter = new RateLimitFilter(
                60, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("POST"));
        telemetryRateLimiter.register(app, "/api/telemetry/events", "/api/telemetry/vitals");

        RateLimitFilter seoRateLimiter = new RateLimitFilter(
                120, Duration.ofMinutes(1), clock, settings.trustProxy(), RateLimitFilter.DEFAULT_MAX_TRACKED_KEYS,
                Set.of("GET"));
        seoRateLimiter.register(app, "/api/seo/*");

        app.get("/api/health", ctx -> {
            try {
                dsl.selectOne().queryTimeout(2).execute();
                ctx.json(Map.of("status", "UP", "db", "UP"));
            } catch (RuntimeException ex) {
                ctx.status(503).json(Map.of("status", "DOWN", "db", "DOWN"));
            }
        });

        AuthRequestContext authContext = new AuthRequestContext(useCases.authenticateToken(), settings.cookieSecure());
        new AuthController(
                useCases.registerUser(),
                useCases.loginUser(),
                useCases.logoutUser(),
                useCases.changePassword(),
                useCases.getUserDetails(),
                authContext
        ).registerRoutes(app);
        new UserController(
                useCases.getUserDetails(),
                useCases.exportUserData(),
                useCases.importUserData(),
                useCases.importImdbRatings(),
                useCases.importLetterboxdArchive(),
                useCases.updateQueryFlavor(),
                useCases.deleteUser(),
                useCases.markMediaSeen(),
                useCases.unmarkMediaSeen(),
                useCases.startMediaProgress(),
                useCases.clearMediaProgress(),
                useCases.updateUserPreferences(),
                useCases.updateUserSubscriptions(),
                authContext,
                clock,
                settings.maxUploadBytes(),
                UserController.DEFAULT_MAX_LETTERBOXD_ZIP_BYTES
        ).registerRoutes(app);
        new ReviewController(
                useCases.createReview(),
                useCases.updateReview(),
                useCases.deleteReview(),
                useCases.deleteUserRating(),
                useCases.getMediaReviews(),
                useCases.listUserReviews(),
                authContext
        ).registerRoutes(app);
        new WatchlistCrudController(
                useCases.importWatchlist(),
                useCases.previewWatchlistImport(),
                useCases.previewWatchlistUpdate(),
                useCases.updateWatchlist(),
                useCases.deleteWatchlist(),
                useCases.createEmptyWatchlist(),
                useCases.addWatchlistItem(),
                useCases.removeWatchlistItem(),
                authContext,
                settings.maxUploadBytes()
        ).registerRoutes(app);
        new WatchlistSharingController(
                useCases.changeVisibility(),
                useCases.subscribeWatchlist(),
                useCases.unsubscribeWatchlist(),
                authContext
        ).registerRoutes(app);
        new WatchlistBrowseController(
                useCases.listAccessible(),
                useCases.listPublic(),
                useCases.getWatchlistItems(),
                useCases.exportWatchlistCsv(),
                useCases.getFilterMetadata(),
                useCases.listWatchProviders(),
                authContext,
                useCases.scoreSource()
        ).registerRoutes(app);
        new WatchlistLibraryController(
                useCases.getLibrary(),
                useCases.searchPublic(),
                useCases.renameWatchlist(),
                useCases.restoreWatchlist(),
                useCases.cloneWatchlist(),
                useCases.pinWatchlist(),
                useCases.setTags(),
                authContext
        ).registerRoutes(app);
        new WatchlistOperationsController(
                useCases.previewWatchlistOperation(),
                useCases.executeWatchlistOperation(),
                useCases.batchAddWatchlistItems(),
                useCases.batchRemoveWatchlistItems(),
                authContext,
                useCases.scoreSource()
        ).registerRoutes(app);
        new SelectionController(
                useCases.selectRandomMedia(),
                authContext,
                useCases.scoreSource()
        ).registerRoutes(app);
        new MediaController(
                useCases.getMediaDetails(),
                useCases.browseMediaCatalog(),
                useCases.searchMediaCatalog(),
                useCases.resolveTmdbMedia(),
                useCases.syncMediaWatchlists(),
                authContext,
                useCases.scoreSource()
        ).registerRoutes(app);
        new TelemetryController(useCases.recordTelemetryEvent(), useCases.recordWebVital()).registerRoutes(app);
        new SeoController(useCases.getSitemap(), useCases.renderPublicSeoPage()).registerRoutes(app);
        new AdminController(
                useCases.getAdminOverview(),
                useCases.listUsersAdmin(),
                useCases.updateUserRoleAdmin(),
                useCases.resetUserPasswordAdmin(),
                useCases.deleteUserAdmin(),
                useCases.listOfficialWatchlistsAdmin(),
                useCases.createOfficialWatchlist(),
                useCases.previewOfficialWatchlistUpdate(),
                useCases.updateOfficialWatchlist(),
                useCases.renameOfficialWatchlist(),
                useCases.setOfficialWatchlistTagsAdmin(),
                useCases.listCuratedTagsAdmin(),
                useCases.addCuratedTagAdmin(),
                useCases.setTagCuratedAdmin(),
                useCases.deleteOfficialWatchlist(),
                useCases.reseedOfficialWatchlists(),
                useCases.triggerCatalogSync(),
                useCases.getTelemetrySummary(),
                authContext,
                settings.maxUploadBytes()
        ).registerRoutes(app);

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

    private static int resolvePositiveEnvInt(String key, int fallback) {
        String raw = System.getenv(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(1, parsed);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int resolveNonNegativeEnvInt(String key, int fallback) {
        String raw = System.getenv(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(0, parsed);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static long resolveRetentionDays() {
        String raw = System.getenv("WATCHLIST_RETENTION_DAYS");
        if (raw == null || raw.isBlank()) {
            return 30L;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return Math.max(1L, parsed);
        } catch (NumberFormatException ex) {
            return 30L;
        }
    }

    private record UseCases(
            RegisterUserUseCase registerUser,
            LoginUserUseCase loginUser,
            LogoutUserUseCase logoutUser,
            AuthenticateTokenUseCase authenticateToken,
            ChangePasswordUseCase changePassword,
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            ImportUserDataUseCase importUserData,
            ImportImdbRatingsUseCase importImdbRatings,
            ImportLetterboxdArchiveUseCase importLetterboxdArchive,
            LetterboxdImportJobRegistry letterboxdImportJobRegistry,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            CreateReviewUseCase createReview,
            UpdateReviewUseCase updateReview,
            DeleteReviewUseCase deleteReview,
            DeleteUserRatingUseCase deleteUserRating,
            GetMediaReviewsUseCase getMediaReviews,
            ListUserReviewsUseCase listUserReviews,
            ImportWatchlistUseCase importWatchlist,
            PreviewWatchlistImportUseCase previewWatchlistImport,
            PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
            UpdateWatchlistUseCase updateWatchlist,
            DeleteWatchlistUseCase deleteWatchlist,
            ChangeWatchlistVisibilityUseCase changeVisibility,
            ListAccessibleWatchlistsUseCase listAccessible,
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistLibraryUseCase getLibrary,
            SearchPublicWatchlistsUseCase searchPublic,
            RenameWatchlistUseCase renameWatchlist,
            RestoreWatchlistUseCase restoreWatchlist,
            CloneWatchlistUseCase cloneWatchlist,
            PinWatchlistUseCase pinWatchlist,
            SetWatchlistTagsUseCase setTags,
            PurgeDeletedWatchlistsUseCase purgeDeletedWatchlists,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            GetFilterMetadataUseCase getFilterMetadata,
            ListWatchProvidersUseCase listWatchProviders,
            SubscribeWatchlistUseCase subscribeWatchlist,
            UnsubscribeWatchlistUseCase unsubscribeWatchlist,
            SelectRandomMediaUseCase selectRandomMedia,
            SeedOfficialWatchlistsUseCase seedOfficialWatchlists,
            SyncMediaCatalogUseCase syncMediaCatalog,
            GetAdminOverviewUseCase getAdminOverview,
            ListUsersAdminUseCase listUsersAdmin,
            UpdateUserRoleAdminUseCase updateUserRoleAdmin,
            ResetUserPasswordAdminUseCase resetUserPasswordAdmin,
            DeleteUserAdminUseCase deleteUserAdmin,
            ListOfficialWatchlistsAdminUseCase listOfficialWatchlistsAdmin,
            CreateOfficialWatchlistUseCase createOfficialWatchlist,
            PreviewOfficialWatchlistUpdateUseCase previewOfficialWatchlistUpdate,
            UpdateOfficialWatchlistUseCase updateOfficialWatchlist,
            RenameOfficialWatchlistUseCase renameOfficialWatchlist,
            SetOfficialWatchlistTagsAdminUseCase setOfficialWatchlistTagsAdmin,
            ListCuratedTagsAdminUseCase listCuratedTagsAdmin,
            AddCuratedTagAdminUseCase addCuratedTagAdmin,
            SetTagCuratedAdminUseCase setTagCuratedAdmin,
            DeleteOfficialWatchlistUseCase deleteOfficialWatchlist,
            ReseedOfficialWatchlistsUseCase reseedOfficialWatchlists,
            TriggerCatalogSyncAdminUseCase triggerCatalogSync,
            RecordTelemetryEventUseCase recordTelemetryEvent,
            RecordWebVitalUseCase recordWebVital,
            GetTelemetrySummaryUseCase getTelemetrySummary,
            PruneTelemetryUseCase pruneTelemetry,
            GetMediaDetailsUseCase getMediaDetails,
            BrowseMediaCatalogUseCase browseMediaCatalog,
            SearchMediaCatalogUseCase searchMediaCatalog,
            ResolveTmdbMediaUseCase resolveTmdbMedia,
            CreateEmptyWatchlistUseCase createEmptyWatchlist,
            AddWatchlistItemUseCase addWatchlistItem,
            RemoveWatchlistItemUseCase removeWatchlistItem,
            SyncMediaWatchlistMembershipUseCase syncMediaWatchlists,
            PreviewWatchlistOperationUseCase previewWatchlistOperation,
            ExecuteWatchlistOperationUseCase executeWatchlistOperation,
            BatchAddWatchlistItemsUseCase batchAddWatchlistItems,
            BatchRemoveWatchlistItemsUseCase batchRemoveWatchlistItems,
            GetSitemapUseCase getSitemap,
            RenderPublicSeoPageUseCase renderPublicSeoPage,
            ScoreSourcePreference scoreSource
    ) {
    }
}
