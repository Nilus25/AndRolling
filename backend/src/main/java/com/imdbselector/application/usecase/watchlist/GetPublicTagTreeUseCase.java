package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagEdge;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagNodeCount;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicTagTreeData;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagSlug;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class GetPublicTagTreeUseCase {
    private static final int MAX_DEPTH = 8;

    private final PublicWatchlistSearchPort searchPort;

    public GetPublicTagTreeUseCase(PublicWatchlistSearchPort searchPort) {
        this.searchPort = Objects.requireNonNull(searchPort);
    }

    public List<PublicTagTreeNode> execute() {
        PublicTagTreeData data = searchPort.loadPublicTagTree();
        if (data == null || data.tags().isEmpty()) {
            return List.of();
        }

        Map<TagSlug, PublicTagNodeCount> nodesBySlug = new LinkedHashMap<>();
        for (PublicTagNodeCount nodeCount : data.tags()) {
            if (nodeCount != null && nodeCount.tag() != null && nodeCount.watchlistCount() > 0) {
                nodesBySlug.putIfAbsent(nodeCount.tag().slug(), nodeCount);
            }
        }
        if (nodesBySlug.isEmpty()) {
            return List.of();
        }

        List<PublicTagEdge> validEdges = new ArrayList<>();
        for (PublicTagEdge edge : data.edges()) {
            if (edge == null || edge.parentSlug() == null || edge.childSlug() == null) {
                continue;
            }
            if (edge.parentSlug().equals(edge.childSlug())) {
                continue;
            }
            if (!nodesBySlug.containsKey(edge.parentSlug()) || !nodesBySlug.containsKey(edge.childSlug())) {
                continue;
            }
            validEdges.add(edge);
        }

        validEdges.sort(Comparator
                .comparingInt(PublicTagEdge::edgeCount).reversed()
                .thenComparing(
                        (PublicTagEdge edge) -> nodesBySlug.get(edge.parentSlug()).tag().curated(),
                        Comparator.reverseOrder()
                )
                .thenComparing(
                        Comparator.comparingInt(
                                (PublicTagEdge edge) -> nodesBySlug.get(edge.parentSlug()).watchlistCount()
                        ).reversed()
                )
                .thenComparing(edge -> edge.parentSlug().value())
                .thenComparing(edge -> edge.childSlug().value()));

        Map<TagSlug, TagSlug> parentByChild = new HashMap<>();
        for (PublicTagEdge edge : validEdges) {
            TagSlug parent = edge.parentSlug();
            TagSlug child = edge.childSlug();
            if (parentByChild.containsKey(child)) {
                continue;
            }
            if (wouldCreateCycle(parent, child, parentByChild)) {
                continue;
            }
            parentByChild.put(child, parent);
        }

        Map<TagSlug, List<TagSlug>> childrenByParent = new HashMap<>();
        List<TagSlug> rootSlugs = new ArrayList<>();
        for (TagSlug slug : nodesBySlug.keySet()) {
            TagSlug parent = parentByChild.get(slug);
            if (parent == null) {
                rootSlugs.add(slug);
            } else {
                childrenByParent.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(slug);
            }
        }

        Comparator<TagSlug> nodeOrder = Comparator
                .comparing((TagSlug slug) -> nodesBySlug.get(slug).tag().curated(), Comparator.reverseOrder())
                .thenComparing(Comparator.comparingInt((TagSlug slug) -> nodesBySlug.get(slug).watchlistCount()).reversed())
                .thenComparing(slug -> nodesBySlug.get(slug).tag().label(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(TagSlug::value);

        rootSlugs.sort(nodeOrder);
        for (List<TagSlug> childList : childrenByParent.values()) {
            childList.sort(nodeOrder);
        }

        List<PublicTagTreeNode> roots = new ArrayList<>(rootSlugs.size());
        Set<TagSlug> globalVisited = new HashSet<>();
        for (TagSlug rootSlug : rootSlugs) {
            if (globalVisited.add(rootSlug)) {
                roots.add(buildNode(rootSlug, nodesBySlug, childrenByParent, globalVisited, 0));
            }
        }
        return List.copyOf(roots);
    }

    private static boolean wouldCreateCycle(
            TagSlug candidateParent,
            TagSlug candidateChild,
            Map<TagSlug, TagSlug> parentByChild
    ) {
        TagSlug current = candidateParent;
        int steps = 0;
        while (current != null && steps <= MAX_DEPTH + 1) {
            if (current.equals(candidateChild)) {
                return true;
            }
            current = parentByChild.get(current);
            steps++;
        }
        return steps > MAX_DEPTH;
    }

    private static PublicTagTreeNode buildNode(
            TagSlug slug,
            Map<TagSlug, PublicTagNodeCount> nodesBySlug,
            Map<TagSlug, List<TagSlug>> childrenByParent,
            Set<TagSlug> visited,
            int depth
    ) {
        PublicTagNodeCount nodeCount = nodesBySlug.get(slug);
        List<TagSlug> childSlugs = depth >= MAX_DEPTH
                ? List.of()
                : childrenByParent.getOrDefault(slug, List.of());
        List<PublicTagTreeNode> children = new ArrayList<>(childSlugs.size());
        for (TagSlug childSlug : childSlugs) {
            if (visited.add(childSlug)) {
                children.add(buildNode(childSlug, nodesBySlug, childrenByParent, visited, depth + 1));
            }
        }
        return new PublicTagTreeNode(nodeCount.tag(), nodeCount.watchlistCount(), List.copyOf(children));
    }

    public record PublicTagTreeNode(
            Tag tag,
            int watchlistCount,
            List<PublicTagTreeNode> children
    ) {
        public PublicTagTreeNode {
            children = children == null ? List.of() : List.copyOf(children);
        }
    }
}
