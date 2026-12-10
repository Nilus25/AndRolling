package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaItemRepository {
    Optional<MediaItem> findById(MediaId id);

    List<MediaItem> findByIds(Collection<MediaId> ids);

    Optional<MediaItem> findByImdbId(ImdbId imdbId);

    List<MediaItem> findByImdbIds(Collection<ImdbId> imdbIds);

    Optional<MediaItem> findByTmdbId(long tmdbId);

    default Optional<MediaItem> findByTmdbId(long tmdbId, MediaType mediaType) {
        return findByTmdbIds(List.of(tmdbId)).stream()
                .filter(item -> mediaType == null || item.mediaType() == mediaType)
                .findFirst();
    }

    List<MediaItem> findByTmdbIds(Collection<Long> tmdbIds);

    default List<MediaItem> findByLowerTitles(Collection<String> lowerTitles) {
        return List.of();
    }

    void insertMissing(List<MediaItem> items);

    void upsertAuthoritative(List<MediaItem> items);

    List<Genre> findDistinctGenres();

    List<MediaType> findDistinctMediaTypes();

    Optional<Integer> findMinReleaseYear();

    List<MediaItem> findItemsNeedingTmdbBackfill(int limit);

    default List<MediaItem> findItemsNeedingTmdbEnrichment(int limit) {
        return findItemsNeedingTmdbBackfill(limit);
    }

    List<MediaItem> findItemsNeedingOmdbEnrichment(int limit);

    long countAll();
}
