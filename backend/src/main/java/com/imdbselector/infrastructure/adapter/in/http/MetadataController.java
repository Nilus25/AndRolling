package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.application.usecase.catalog.ListWatchProvidersUseCase;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.infrastructure.adapter.in.http.dto.MetadataDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;

public final class MetadataController {
    private final GetFilterMetadataUseCase getFilterMetadata;
    private final ListWatchProvidersUseCase listWatchProviders;

    public MetadataController(
            GetFilterMetadataUseCase getFilterMetadata,
            ListWatchProvidersUseCase listWatchProviders
    ) {
        this.getFilterMetadata = Objects.requireNonNull(getFilterMetadata, "getFilterMetadata must not be null");
        this.listWatchProviders = listWatchProviders;
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/metadata/filters", ctx ->
                ctx.json(MetadataDtos.FilterMetadataResponse.from(getFilterMetadata.execute())));

        app.get("/api/metadata/watch-providers", ctx -> {
            if (listWatchProviders == null) {
                ctx.json(List.of());
                return;
            }
            String rawRegion = ctx.queryParam("region");
            RegionCode region = (rawRegion == null || rawRegion.isBlank()) ? null : RegionCode.of(rawRegion);
            List<MetadataDtos.WatchProviderResponse> providers = listWatchProviders.execute(region).stream()
                    .map(MetadataDtos.WatchProviderResponse::from)
                    .toList();
            ctx.json(providers);
        });
    }
}
