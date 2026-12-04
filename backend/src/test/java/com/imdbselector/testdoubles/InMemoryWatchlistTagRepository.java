package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class InMemoryWatchlistTagRepository implements WatchlistTagRepository {
    private final Map<String, WatchlistTag> availableTags = new LinkedHashMap<>();
    private final Map<WatchlistId, List<WatchlistTag>> tagsByWatchlist = new HashMap<>();

    public InMemoryWatchlistTagRepository(WatchlistTag... seededTags) {
        for (WatchlistTag tag : seededTags) {
            availableTags.put(tag.slug().value(), tag);
        }
    }

    @Override
    public Map<WatchlistId, List<WatchlistTag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        Map<WatchlistId, List<WatchlistTag>> result = new LinkedHashMap<>();
        for (WatchlistId id : watchlistIds) {
            List<WatchlistTag> tags = tagsByWatchlist.get(id);
            if (tags != null && !tags.isEmpty()) {
                result.put(id, List.copyOf(tags));
            }
        }
        return result;
    }

    @Override
    public List<WatchlistTag> findTagsByWatchlistId(WatchlistId watchlistId) {
        return List.copyOf(tagsByWatchlist.getOrDefault(watchlistId, List.of()));
    }

    @Override
    public void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs) {
        List<WatchlistTag> resolved = new ArrayList<>(tagSlugs.size());
        for (TagSlug slug : tagSlugs) {
            WatchlistTag tag = availableTags.get(slug.value());
            if (tag == null) {
                throw new ResourceNotFoundException("Tag not found: " + slug.value());
            }
            resolved.add(tag);
        }
        tagsByWatchlist.put(watchlistId, resolved);
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        tagsByWatchlist.remove(watchlistId);
    }

    @Override
    public List<WatchlistTag> searchAvailableTags(String query, int limit) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return availableTags.values().stream()
                .filter(tag -> normalized.isEmpty()
                        || tag.label().toLowerCase(Locale.ROOT).contains(normalized)
                        || tag.slug().value().contains(normalized))
                .limit(limit)
                .toList();
    }
}
