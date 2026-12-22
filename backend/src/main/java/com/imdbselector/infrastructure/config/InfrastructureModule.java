package com.imdbselector.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.AsyncCatalogResolutionExecutor;
import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.application.usecase.user.LetterboxdImportJobRegistry;
import com.imdbselector.infrastructure.adapter.out.catalog.BoundedCatalogResolutionExecutor;
import com.imdbselector.infrastructure.adapter.out.catalog.CompositeMediaCatalogAdapter;
import com.imdbselector.infrastructure.adapter.out.catalog.HttpLetterboxdLinkResolver;
import com.imdbselector.infrastructure.adapter.out.catalog.OmdbCatalogClient;
import com.imdbselector.infrastructure.adapter.out.catalog.TmdbCatalogClient;
import com.imdbselector.infrastructure.adapter.out.csv.ClasspathOfficialCatalogSource;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.infrastructure.adapter.out.csv.ZipLetterboxdArchiveParser;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogEnrichmentReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogEnrichmentRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSearchReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSeoReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCatalogSyncStateRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqCommunityTagRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqFriendshipRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqMediaFilterLookupAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqMediaItemRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqPublicWatchlistSearchAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqReviewRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTelemetryRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTransactionManager;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqUserRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqUserTagVoteRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqVirtualWatchlistReadAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistDirectShareRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistLikeRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistPinRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistQueryAdapter;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistRoomRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistSubscriptionRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistTagRepository;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

record InfrastructureModule(
        JooqTransactionManager txManager,
        Clock clock,
        CatalogSettings catalogSettings,
        SeoSettings seoSettings,
        JooqMediaItemRepository mediaRepo,
        JooqCatalogEnrichmentRepository enrichmentRepo,
        JooqCatalogEnrichmentReadAdapter enrichmentReadAdapter,
        JooqCatalogSearchReadAdapter catalogSearchReadAdapter,
        JooqCatalogSeoReadAdapter catalogSeoReadAdapter,
        JooqCatalogSyncStateRepository syncStateRepo,
        JooqUserRepository userRepo,
        JooqWatchlistRepository watchlistRepo,
        JooqWatchlistSubscriptionRepository subscriptionRepo,
        JooqWatchlistPinRepository pinRepo,
        JooqWatchlistTagRepository tagRepo,
        JooqCommunityTagRepository communityTagRepo,
        JooqFriendshipRepository friendshipRepo,
        JooqWatchlistDirectShareRepository directShareRepo,
        JooqWatchlistRoomRepository roomRepo,
        JooqWatchlistLikeRepository likeRepo,
        JooqPublicWatchlistSearchAdapter publicSearchAdapter,
        JooqVirtualWatchlistReadAdapter virtualReadAdapter,
        JooqMediaFilterLookupAdapter mediaFilterLookupAdapter,
        JooqWatchlistQueryAdapter watchlistQueryAdapter,
        JooqTelemetryRepository telemetryRepo,
        JooqReviewRepository reviewRepo,
        JooqUserTagVoteRepository tagVoteRepo,
        OpenCsvWatchlistParser csvParser,
        OpenCsvWatchlistWriter csvWriter,
        ClasspathOfficialCatalogSource officialCatalogSource,
        CompositeMediaCatalogAdapter catalogLookup,
        boolean externalCatalogConfigured,
        PasswordHasherPort passwordHasher,
        TokenPort tokenPort,
        AsyncCatalogResolutionExecutor catalogExecutor,
        LetterboxdImportJobRegistry letterboxdImportJobRegistry,
        ZipLetterboxdArchiveParser letterboxdArchiveParser,
        HttpLetterboxdLinkResolver letterboxdLinkResolver
) {
    private static final Logger log = LoggerFactory.getLogger(InfrastructureModule.class);

    static InfrastructureModule create(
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
        JooqCommunityTagRepository communityTagRepo = new JooqCommunityTagRepository(dsl);
        JooqFriendshipRepository friendshipRepo = new JooqFriendshipRepository(dsl);
        JooqWatchlistDirectShareRepository directShareRepo = new JooqWatchlistDirectShareRepository(dsl);
        JooqWatchlistRoomRepository roomRepo = new JooqWatchlistRoomRepository(dsl);
        JooqWatchlistLikeRepository likeRepo = new JooqWatchlistLikeRepository(dsl);
        JooqPublicWatchlistSearchAdapter publicSearchAdapter = new JooqPublicWatchlistSearchAdapter(dsl, tagRepo, likeRepo);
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
        PasswordHasherPort passwordHasher = new BcryptPasswordHasher();
        TokenPort tokenPort = new JwtTokenAdapter(settings.jwtSecret(), clock, Duration.ofDays(14));
        AsyncCatalogResolutionExecutor catalogExecutor = new BoundedCatalogResolutionExecutor();
        LetterboxdImportJobRegistry letterboxdImportJobRegistry = new LetterboxdImportJobRegistry(
                clock,
                (jobId, failure) -> log.error("Letterboxd import job {} failed unexpectedly", jobId, failure)
        );
        ZipLetterboxdArchiveParser letterboxdArchiveParser = new ZipLetterboxdArchiveParser();
        HttpLetterboxdLinkResolver letterboxdLinkResolver = new HttpLetterboxdLinkResolver();

        return new InfrastructureModule(
                txManager,
                clock,
                catalogSettings,
                seoSettings,
                mediaRepo,
                enrichmentRepo,
                enrichmentReadAdapter,
                catalogSearchReadAdapter,
                catalogSeoReadAdapter,
                syncStateRepo,
                userRepo,
                watchlistRepo,
                subscriptionRepo,
                pinRepo,
                tagRepo,
                communityTagRepo,
                friendshipRepo,
                directShareRepo,
                roomRepo,
                likeRepo,
                publicSearchAdapter,
                virtualReadAdapter,
                mediaFilterLookupAdapter,
                watchlistQueryAdapter,
                telemetryRepo,
                reviewRepo,
                tagVoteRepo,
                csvParser,
                csvWriter,
                officialCatalogSource,
                catalogLookup,
                externalCatalogConfigured,
                passwordHasher,
                tokenPort,
                catalogExecutor,
                letterboxdImportJobRegistry,
                letterboxdArchiveParser,
                letterboxdLinkResolver
        );
    }
}
