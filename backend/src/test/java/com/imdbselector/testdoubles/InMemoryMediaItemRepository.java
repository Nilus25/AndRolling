package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryMediaItemRepository implements MediaItemRepository {
    private final Map<ImdbId, MediaItem> store = new HashMap<>();

    public InMemoryMediaItemRepository(List<MediaItem> initialItems) {
        upsertAll(initialItems);
    }

    public InMemoryMediaItemRepository() {
    }

    @Override
    public void upsertAll(List<MediaItem> items) {
        if (items == null) {
            return;
        }
        for (MediaItem item : items) {
            store.put(item.imdbId(), item);
        }
    }

    @Override
    public Optional<MediaItem> findById(ImdbId imdbId) {
        return Optional.ofNullable(store.get(imdbId));
    }

    @Override
    public List<MediaItem> findByIds(Collection<ImdbId> imdbIds) {
        if (imdbIds == null || imdbIds.isEmpty()) {
            return List.of();
        }
        return imdbIds.stream().map(store::get).filter(Objects::nonNull).toList();
    }

    @Override
    public long countAll() {
        return store.size();
    }
}
