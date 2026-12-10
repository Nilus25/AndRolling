package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CatalogSeoReadPort {

    long countIndexableMedia();

    List<SitemapMediaEntry> findSitemapMediaPage(int offset, int limit);

    List<SitemapWatchlistEntry> findSitemapPublicWatchlists();

    Optional<PublicWatchlistSeoDetails> findPublicWatchlistDetails(WatchlistId id, int previewLimit);

    record SitemapMediaEntry(
            MediaId id,
            String title,
            ReleaseYear releaseYear,
            Instant updatedAt
    ) {
    }

    record SitemapWatchlistEntry(
            WatchlistId id,
            String name,
            Instant updatedAt
    ) {
    }

    record PublicWatchlistPreviewItem(
            MediaId id,
            String title,
            ReleaseYear releaseYear,
            String posterPath,
            MediaType mediaType
    ) {
    }

    record PublicWatchlistSeoDetails(
            WatchlistId id,
            String name,
            boolean official,
            Instant updatedAt,
            int totalItems,
            List<PublicWatchlistPreviewItem> previewItems
    ) {
    }
}
