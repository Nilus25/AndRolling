package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface CatalogSearchReadPort {

    record LocalSearchHit(
            MediaId mediaId,
            Long tmdbId,
            MediaType mediaType,
            String title,
            String originalTitle,
            Integer releaseYear,
            String posterPath,
            BigDecimal imdbRating,
            BigDecimal tmdbRating,
            BigDecimal appRating,
            Integer appRatingCount,
            BigDecimal popularity,
            String overview
    ) {
    }

    List<LocalSearchHit> searchLocalCatalog(String query, int limit);

    Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(UserId ownerId, Collection<MediaId> mediaIds);

    default List<WatchlistId> findOwnedWatchlistsContaining(UserId ownerId, MediaId mediaId) {
        if (ownerId == null || mediaId == null) {
            return List.of();
        }
        return findOwnedWatchlistsContaining(ownerId, List.of(mediaId))
                .getOrDefault(mediaId, List.of());
    }
}
