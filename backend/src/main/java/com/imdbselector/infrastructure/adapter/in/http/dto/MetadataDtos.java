package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.domain.valueobject.WatchProviderOption;

import java.util.List;
import java.util.Set;

public final class MetadataDtos {
    private MetadataDtos() {
    }

    public record FilterMetadataResponse(
            List<String> genres,
            List<String> mediaTypes,
            int minYear,
            List<String> originCountries,
            List<String> originalLanguages,
            List<String> certifications,
            List<String> seriesStatuses,
            List<String> popularTags
    ) {
        public static FilterMetadataResponse from(GetFilterMetadataUseCase.FilterMetadata metadata) {
            return new FilterMetadataResponse(
                    metadata.genres(),
                    metadata.mediaTypes(),
                    metadata.minYear(),
                    metadata.originCountries(),
                    metadata.originalLanguages(),
                    metadata.certifications(),
                    metadata.seriesStatuses(),
                    metadata.popularTags()
            );
        }
    }

    public record WatchProviderResponse(
            int providerId,
            String name,
            String logoPath,
            int displayPriority,
            Set<String> availableRegions,
            boolean featured
    ) {
        public static WatchProviderResponse from(WatchProviderOption option) {
            return new WatchProviderResponse(
                    option.providerId(),
                    option.name(),
                    option.logoPath(),
                    option.displayPriority(),
                    option.availableRegions(),
                    option.featured()
            );
        }
    }
}
