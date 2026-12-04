package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface WatchlistTagRepository {
    Map<WatchlistId, List<WatchlistTag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds);

    List<WatchlistTag> findTagsByWatchlistId(WatchlistId watchlistId);

    void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs);

    void deleteByWatchlistId(WatchlistId watchlistId);

    List<WatchlistTag> searchAvailableTags(String query, int limit);
}
