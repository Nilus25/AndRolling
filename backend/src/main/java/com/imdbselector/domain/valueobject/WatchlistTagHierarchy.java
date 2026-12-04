package com.imdbselector.domain.valueobject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record WatchlistTagHierarchy(List<TagSlug> tags, List<TagLink> links) {
    public static final int MAX_TAGS_PER_WATCHLIST = 10;

    public WatchlistTagHierarchy {
        Set<TagSlug> uniqueTags = new LinkedHashSet<>();
        if (tags != null) {
            for (TagSlug tag : tags) {
                if (tag != null) {
                    uniqueTags.add(tag);
                }
            }
        }
        if (uniqueTags.size() > MAX_TAGS_PER_WATCHLIST) {
            throw new IllegalArgumentException("A watchlist can have at most " + MAX_TAGS_PER_WATCHLIST + " tags");
        }

        Set<TagLink> uniqueLinks = new LinkedHashSet<>();
        if (links != null) {
            for (TagLink link : links) {
                if (link != null) {
                    if (!uniqueTags.contains(link.parentSlug()) || !uniqueTags.contains(link.childSlug())) {
                        throw new IllegalArgumentException("Tag dependency links must reference tags assigned to the watchlist");
                    }
                    uniqueLinks.add(link);
                }
            }
        }

        List<TagSlug> orderedTags = List.copyOf(uniqueTags);
        List<TagLink> orderedLinks = List.copyOf(uniqueLinks);
        ensureAcyclic(orderedTags, orderedLinks);

        tags = orderedTags;
        links = orderedLinks;
    }

    private static void ensureAcyclic(List<TagSlug> orderedTags, List<TagLink> orderedLinks) {
        Map<TagSlug, List<TagSlug>> adjacency = new HashMap<>();
        for (TagLink link : orderedLinks) {
            adjacency.computeIfAbsent(link.parentSlug(), ignored -> new ArrayList<>()).add(link.childSlug());
        }
        Map<TagSlug, Integer> state = new HashMap<>();
        for (TagSlug slug : orderedTags) {
            if (state.getOrDefault(slug, 0) == 0 && hasCycle(slug, adjacency, state)) {
                throw new IllegalArgumentException("Tag dependency links must not contain cycles");
            }
        }
    }

    private static boolean hasCycle(
            TagSlug current,
            Map<TagSlug, List<TagSlug>> adjacency,
            Map<TagSlug, Integer> state
    ) {
        state.put(current, 1);
        List<TagSlug> children = adjacency.getOrDefault(current, List.of());
        for (TagSlug child : children) {
            int childState = state.getOrDefault(child, 0);
            if (childState == 1) {
                return true;
            }
            if (childState == 0 && hasCycle(child, adjacency, state)) {
                return true;
            }
        }
        state.put(current, 2);
        return false;
    }
}
