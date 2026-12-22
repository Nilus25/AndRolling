package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.catalog.BrowseMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.catalog.ListWatchProvidersUseCase;
import com.imdbselector.application.usecase.catalog.ResolveTmdbMediaUseCase;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.application.usecase.seo.GetSitemapUseCase;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase;
import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.MediaController;
import com.imdbselector.infrastructure.adapter.in.http.MetadataController;
import com.imdbselector.infrastructure.adapter.in.http.SeoController;
import io.javalin.Javalin;

record CatalogAndSeoModule(
        SyncMediaCatalogUseCase syncMediaCatalog,
        GetFilterMetadataUseCase getFilterMetadata,
        ListWatchProvidersUseCase listWatchProviders,
        GetMediaDetailsUseCase getMediaDetails,
        BrowseMediaCatalogUseCase browseMediaCatalog,
        SearchMediaCatalogUseCase searchMediaCatalog,
        ResolveTmdbMediaUseCase resolveTmdbMedia,
        GetSitemapUseCase getSitemap,
        RenderPublicSeoPageUseCase renderPublicSeoPage,
        ScoreSourcePreference scoreSource
) {
    static CatalogAndSeoModule create(
            InfrastructureModule infra,
            AccessibleWatchlistReferenceResolver listReferenceResolver
    ) {
        CatalogSettings catalog = infra.catalogSettings();
        SeoSettings seo = infra.seoSettings();
        RegionCode defaultWatchRegion = catalog.watchRegions().stream()
                .findFirst()
                .map(RegionCode::of)
                .orElseGet(() -> RegionCode.of("ES"));

        GetMediaDetailsUseCase getMediaDetails = new GetMediaDetailsUseCase(
                infra.enrichmentReadAdapter(),
                infra.userRepo(),
                infra.reviewRepo(),
                infra.catalogSearchReadAdapter(),
                infra.communityTagRepo(),
                defaultWatchRegion);

        return new CatalogAndSeoModule(
                new SyncMediaCatalogUseCase(
                        infra.mediaRepo(),
                        infra.catalogLookup(),
                        infra.syncStateRepo(),
                        infra.enrichmentRepo(),
                        infra.clock(),
                        catalog.syncMaxItems(),
                        catalog.discoveryMinVotes(),
                        catalog.tmdbBatchSize()),
                new GetFilterMetadataUseCase(infra.mediaRepo(), infra.mediaFilterLookupAdapter()),
                new ListWatchProvidersUseCase(infra.mediaFilterLookupAdapter(), catalog.featuredWatchProviders()),
                getMediaDetails,
                new BrowseMediaCatalogUseCase(
                        infra.catalogSearchReadAdapter(),
                        infra.userRepo(),
                        listReferenceResolver,
                        defaultWatchRegion,
                        catalog.scoreSource()),
                new SearchMediaCatalogUseCase(
                        infra.catalogSearchReadAdapter(),
                        infra.catalogLookup(),
                        infra.userRepo(),
                        listReferenceResolver,
                        defaultWatchRegion,
                        catalog.scoreSource()),
                new ResolveTmdbMediaUseCase(
                        infra.mediaRepo(),
                        infra.catalogLookup(),
                        infra.enrichmentRepo(),
                        getMediaDetails,
                        infra.txManager(),
                        infra.clock()),
                new GetSitemapUseCase(infra.catalogSeoReadAdapter(), seo.publicSiteUrl(), seo.noIndex()),
                new RenderPublicSeoPageUseCase(
                        infra.enrichmentReadAdapter(),
                        infra.catalogSeoReadAdapter(),
                        seo.publicSiteUrl(),
                        seo.noIndex(),
                        catalog.defaultWatchRegion()),
                catalog.scoreSource()
        );
    }

    void registerRoutes(Javalin app, AuthRequestContext authContext, WatchlistModule watchlistModule) {
        new MetadataController(getFilterMetadata, listWatchProviders).registerRoutes(app);
        new MediaController(
                getMediaDetails,
                browseMediaCatalog,
                searchMediaCatalog,
                resolveTmdbMedia,
                watchlistModule.syncMediaWatchlists(),
                authContext,
                scoreSource
        ).registerRoutes(app);
        new SeoController(getSitemap, renderPublicSeoPage).registerRoutes(app);
    }
}
