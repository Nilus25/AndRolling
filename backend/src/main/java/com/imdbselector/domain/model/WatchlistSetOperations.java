package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pure domain set algebra and diff computations over watchlist item identifiers.
 */
public final class WatchlistSetOperations {
    private WatchlistSetOperations() {
    }

    public record DiffResult(List<MediaId> newIds, List<MediaId> duplicateIds) {
        public DiffResult {
            newIds = newIds == null ? List.of() : List.copyOf(newIds);
            duplicateIds = duplicateIds == null ? List.of() : List.copyOf(duplicateIds);
        }
    }

    public static List<MediaId> compute(
            WatchlistOperationMode mode,
            Collection<MediaId> sourceA,
            Collection<MediaId> sourceB
    ) {
        Objects.requireNonNull(mode, "mode must not be null");
        List<MediaId> distinctA = deduplicate(sourceA);
        if (!mode.requiresSecondSource()) {
            return distinctA;
        }
        List<MediaId> distinctB = deduplicate(sourceB);
        return switch (mode) {
            case COPY, FILTER_SLICE -> distinctA;
            case UNION -> union(distinctA, distinctB);
            case INTERSECTION -> intersection(distinctA, distinctB);
            case DIFFERENCE -> difference(distinctA, distinctB);
        };
    }

    public static DiffResult diffAgainstTarget(
            Collection<MediaId> candidates,
            Collection<MediaId> existingTargetIds
    ) {
        List<MediaId> distinctCandidates = deduplicate(candidates);
        if (distinctCandidates.isEmpty()) {
            return new DiffResult(List.of(), List.of());
        }
        Set<MediaId> targetSet = existingTargetIds == null || existingTargetIds.isEmpty()
                ? Set.of()
                : new LinkedHashSet<>(existingTargetIds);
        if (targetSet.isEmpty()) {
            return new DiffResult(distinctCandidates, List.of());
        }
        List<MediaId> newIds = new ArrayList<>();
        List<MediaId> duplicateIds = new ArrayList<>();
        for (MediaId candidate : distinctCandidates) {
            if (targetSet.contains(candidate)) {
                duplicateIds.add(candidate);
            } else {
                newIds.add(candidate);
            }
        }
        return new DiffResult(newIds, duplicateIds);
    }

    private static List<MediaId> union(List<MediaId> a, List<MediaId> b) {
        Set<MediaId> combined = new LinkedHashSet<>(a.size() + b.size());
        combined.addAll(a);
        combined.addAll(b);
        return List.copyOf(combined);
    }

    private static List<MediaId> intersection(List<MediaId> a, List<MediaId> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return List.of();
        }
        Set<MediaId> setB = new LinkedHashSet<>(b);
        List<MediaId> result = new ArrayList<>();
        for (MediaId id : a) {
            if (setB.contains(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    private static List<MediaId> difference(List<MediaId> a, List<MediaId> b) {
        if (a.isEmpty()) {
            return List.of();
        }
        if (b.isEmpty()) {
            return a;
        }
        Set<MediaId> setB = new LinkedHashSet<>(b);
        List<MediaId> result = new ArrayList<>();
        for (MediaId id : a) {
            if (!setB.contains(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    private static List<MediaId> deduplicate(Collection<MediaId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<MediaId> ordered = new LinkedHashSet<>(ids.size());
        for (MediaId id : ids) {
            if (id != null) {
                ordered.add(id);
            }
        }
        return List.copyOf(ordered);
    }
}
