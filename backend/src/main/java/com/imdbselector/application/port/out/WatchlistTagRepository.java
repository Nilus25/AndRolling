package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface WatchlistTagRepository {
    Map<WatchlistId, List<Tag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds);

    List<Tag> findTagsByWatchlistId(WatchlistId watchlistId);

    Map<WatchlistId, List<TagLink>> findTagLinksByWatchlistIds(Collection<WatchlistId> watchlistIds);

    List<TagLink> findTagLinksByWatchlistId(WatchlistId watchlistId);

    default void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs) {
        replaceTags(watchlistId, tagSlugs, List.of());
    }

    void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs, List<TagLink> tagLinks);

    void deleteByWatchlistId(WatchlistId watchlistId);

    List<Tag> searchAvailableTags(String query, int limit);

    List<Tag> findCuratedTags();

    default Tag upsertCuratedTag(TagSlug slug, String label) {
        return upsertTag(slug, label, true);
    }

    Tag upsertTag(TagSlug slug, String label, boolean curated);

    default void ensureTagExists(TagSlug slug, String label) {
        upsertTag(slug, label, false);
    }

    Tag setTagCurated(TagSlug slug, boolean curated);
}
