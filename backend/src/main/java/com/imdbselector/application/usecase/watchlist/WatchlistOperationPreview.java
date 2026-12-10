package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;

import java.util.List;
import java.util.Objects;

public record WatchlistOperationPreview(
        WatchlistOperationMode mode,
        int sourceACount,
        int sourceBCount,
        int matchedCount,
        int newItemCount,
        int duplicateCount,
        boolean truncated,
        List<MediaItem> newItems,
        List<MediaItem> duplicateItems
) {
    public WatchlistOperationPreview {
        Objects.requireNonNull(mode, "mode must not be null");
        newItems = newItems == null ? List.of() : List.copyOf(newItems);
        duplicateItems = duplicateItems == null ? List.of() : List.copyOf(duplicateItems);
    }
}
