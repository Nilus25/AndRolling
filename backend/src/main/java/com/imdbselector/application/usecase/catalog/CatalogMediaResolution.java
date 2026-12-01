package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class CatalogMediaResolution {
    private CatalogMediaResolution() {
    }

    public static List<MediaItem> resolveAndInsertMissing(
            MediaItemRepository mediaItemRepository,
            List<MediaItem> parsedItems
    ) {
        if (parsedItems == null || parsedItems.isEmpty()) {
            return List.of();
        }
        List<ImdbId> imdbIds = parsedItems.stream()
                .map(MediaItem::imdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<ImdbId, MediaItem> existingByImdbId = new LinkedHashMap<>();
        if (!imdbIds.isEmpty()) {
            for (MediaItem existing : mediaItemRepository.findByImdbIds(imdbIds)) {
                if (existing.imdbId() != null) {
                    existingByImdbId.putIfAbsent(existing.imdbId(), existing);
                }
            }
        }

        Map<ImdbId, MediaItem> newlyResolvedByImdbId = new LinkedHashMap<>();
        List<MediaItem> missing = new ArrayList<>();
        List<MediaItem> resolved = new ArrayList<>(parsedItems.size());

        for (MediaItem candidate : parsedItems) {
            ImdbId imdbId = candidate.imdbId();
            if (imdbId != null && existingByImdbId.containsKey(imdbId)) {
                resolved.add(existingByImdbId.get(imdbId));
            } else if (imdbId != null && newlyResolvedByImdbId.containsKey(imdbId)) {
                resolved.add(newlyResolvedByImdbId.get(imdbId));
            } else {
                if (imdbId != null) {
                    newlyResolvedByImdbId.put(imdbId, candidate);
                }
                missing.add(candidate);
                resolved.add(candidate);
            }
        }

        if (!missing.isEmpty()) {
            mediaItemRepository.insertMissing(missing);
        }
        return resolved;
    }
}
