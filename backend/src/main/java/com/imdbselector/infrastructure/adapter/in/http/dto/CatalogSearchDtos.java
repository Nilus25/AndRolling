package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter;
import com.imdbselector.application.usecase.catalog.BrowseMediaCatalogUseCase.BrowseResponse;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase.CatalogSearchItem;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase.SearchResponse;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.math.BigDecimal;
import java.util.List;

public final class CatalogSearchDtos {
    private CatalogSearchDtos() {
    }

    public record ResolveTmdbRequest(
            long tmdbId,
            String mediaType,
            String region
    ) {
    }

    public record SyncMediaWatchlistsRequest(
            List<String> watchlistIds
    ) {
    }

    public record SyncMediaWatchlistsResponse(
            List<String> watchlistIds
    ) {
    }

    public record CatalogSearchItemResponse(
            String mediaId,
            Long tmdbId,
            String mediaType,
            String title,
            String originalTitle,
            String director,
            Integer releaseYear,
            Integer runtimeMinutes,
            String posterPath,
            BigDecimal rating,
            BigDecimal tmdbRating,
            BigDecimal imdbRating,
            BigDecimal appRating,
            Integer appRatingCount,
            BigDecimal userRating,
            BigDecimal popularity,
            String overview,
            List<String> genres,
            boolean inLocalCatalog,
            List<String> inOwnedWatchlistIds
    ) {
        public static CatalogSearchItemResponse from(CatalogSearchItem item, ScoreSourcePreference preference) {
            BigDecimal displayRating = resolveDisplayRating(item, preference);
            List<String> watchlistIds = item.inOwnedWatchlistIds().stream()
                    .map(id -> id.value().toString())
                    .toList();
            return new CatalogSearchItemResponse(
                    item.mediaId() == null ? null : item.mediaId().value().toString(),
                    item.tmdbId(),
                    item.mediaType() == null ? null : item.mediaType().label(),
                    item.title(),
                    item.originalTitle(),
                    item.director(),
                    item.releaseYear(),
                    item.runtimeMinutes(),
                    item.posterPath(),
                    displayRating,
                    item.tmdbRating(),
                    item.imdbRating(),
                    item.appRating(),
                    item.appRatingCount(),
                    item.userRating(),
                    item.popularity(),
                    item.overview(),
                    item.genres() == null ? List.of() : item.genres(),
                    item.inLocalCatalog(),
                    watchlistIds
            );
        }

        private static BigDecimal resolveDisplayRating(CatalogSearchItem item, ScoreSourcePreference preference) {
            ScoreSourcePreference effective = preference == null ? ScoreSourcePreference.OMDB : preference;
            return switch (effective) {
                case TMDB -> item.tmdbRating() != null ? item.tmdbRating() : item.imdbRating();
                case ANDROLLING -> (item.appRating() != null && item.appRatingCount() != null && item.appRatingCount() > 0)
                        ? item.appRating()
                        : (item.imdbRating() != null ? item.imdbRating() : item.tmdbRating());
                case OMDB -> item.imdbRating() != null ? item.imdbRating() : item.tmdbRating();
            };
        }
    }

    public record CatalogSearchResponse(
            String query,
            boolean tmdbIncluded,
            boolean hasMore,
            Integer nextOffset,
            List<CatalogSearchItemResponse> items
    ) {
        public static CatalogSearchResponse from(SearchResponse response, ScoreSourcePreference preference) {
            List<CatalogSearchItemResponse> items = response.items().stream()
                    .map(item -> CatalogSearchItemResponse.from(item, preference))
                    .toList();
            return new CatalogSearchResponse(
                    response.query(),
                    response.tmdbIncluded(),
                    response.hasMore(),
                    response.nextOffset(),
                    items
            );
        }
    }

    public record CatalogBrowseResponse(
            String type,
            int offset,
            int limit,
            boolean hasMore,
            Integer nextOffset,
            List<CatalogSearchItemResponse> items
    ) {
        public static CatalogBrowseResponse from(BrowseResponse response, ScoreSourcePreference preference) {
            List<CatalogSearchItemResponse> items = response.items().stream()
                    .map(item -> CatalogSearchItemResponse.from(item, preference))
                    .toList();
            String typeLabel = switch (response.typeFilter() == null ? MediaTypeFilter.ALL : response.typeFilter()) {
                case MOVIE -> "movie";
                case SERIES -> "tv";
                case ALL -> "all";
            };
            return new CatalogBrowseResponse(
                    typeLabel,
                    response.offset(),
                    response.limit(),
                    response.hasMore(),
                    response.nextOffset(),
                    items
            );
        }
    }
}
