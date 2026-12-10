package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class InMemoryWatchlistTagRepository implements WatchlistTagRepository {
    private final Map<String, Tag> availableTags = new LinkedHashMap<>();
    private final Map<WatchlistId, List<Tag>> tagsByWatchlist = new HashMap<>();
    private final Map<WatchlistId, List<TagLink>> linksByWatchlist = new HashMap<>();

    public InMemoryWatchlistTagRepository(Tag... seededTags) {
        for (Tag tag : seededTags) {
            availableTags.put(tag.slug().value(), tag);
        }
    }

    @Override
    public Map<WatchlistId, List<Tag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        Map<WatchlistId, List<Tag>> result = new LinkedHashMap<>();
        for (WatchlistId id : watchlistIds) {
            List<Tag> tags = tagsByWatchlist.get(id);
            if (tags != null && !tags.isEmpty()) {
                result.put(id, List.copyOf(tags));
            }
        }
        return result;
    }

    @Override
    public List<Tag> findTagsByWatchlistId(WatchlistId watchlistId) {
        return List.copyOf(tagsByWatchlist.getOrDefault(watchlistId, List.of()));
    }

    @Override
    public Map<WatchlistId, List<TagLink>> findTagLinksByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        Map<WatchlistId, List<TagLink>> result = new LinkedHashMap<>();
        for (WatchlistId id : watchlistIds) {
            List<TagLink> links = linksByWatchlist.get(id);
            if (links != null && !links.isEmpty()) {
                result.put(id, List.copyOf(links));
            }
        }
        return result;
    }

    @Override
    public List<TagLink> findTagLinksByWatchlistId(WatchlistId watchlistId) {
        return List.copyOf(linksByWatchlist.getOrDefault(watchlistId, List.of()));
    }

    @Override
    public void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs, List<TagLink> tagLinks) {
        List<Tag> resolved = new ArrayList<>(tagSlugs.size());
        for (TagSlug slug : tagSlugs) {
            Tag tag = availableTags.get(slug.value());
            if (tag == null) {
                throw new ResourceNotFoundException("Tag not found: " + slug.value());
            }
            resolved.add(tag);
        }
        tagsByWatchlist.put(watchlistId, resolved);
        linksByWatchlist.put(watchlistId, tagLinks == null ? List.of() : List.copyOf(tagLinks));
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        tagsByWatchlist.remove(watchlistId);
        linksByWatchlist.remove(watchlistId);
    }

    @Override
    public List<Tag> searchAvailableTags(String query, int limit) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return availableTags.values().stream()
                    .filter(Tag::curated)
                    .limit(limit)
                    .toList();
        }
        return availableTags.values().stream()
                .filter(tag -> tag.label().toLowerCase(Locale.ROOT).contains(normalized)
                        || tag.slug().value().contains(normalized))
                .limit(limit)
                .toList();
    }

    @Override
    public List<Tag> findCuratedTags() {
        return availableTags.values().stream()
                .filter(Tag::curated)
                .sorted(Comparator.comparing(Tag::label))
                .toList();
    }

    @Override
    public Tag upsertTag(TagSlug slug, String label, boolean curated) {
        Tag existing = availableTags.get(slug.value());
        Tag updated = existing != null
                ? new Tag(existing.id(), existing.slug(), existing.label(), existing.origin(), existing.tmdbKeywordId(), curated)
                : new Tag(new TagId(UUID.randomUUID()), slug, label, TagOrigin.SYSTEM, null, curated);
        availableTags.put(slug.value(), updated);
        return updated;
    }

    @Override
    public void ensureTagExists(TagSlug slug, String label) {
        availableTags.putIfAbsent(
                slug.value(),
                new Tag(new TagId(UUID.randomUUID()), slug, label, TagOrigin.USER, null, false)
        );
    }

    @Override
    public Tag setTagCurated(TagSlug slug, boolean curated) {
        Tag existing = availableTags.get(slug.value());
        if (existing == null) {
            throw new ResourceNotFoundException("Tag not found: " + slug.value());
        }
        Tag updated = new Tag(existing.id(), existing.slug(), existing.label(), existing.origin(), existing.tmdbKeywordId(), curated);
        availableTags.put(slug.value(), updated);
        return updated;
    }
}
