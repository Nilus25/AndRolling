package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.MediaItem;

import java.util.List;

public record WatchlistDiff(List<MediaItem> added, List<MediaItem> removed) {
    public WatchlistDiff {
        added = added == null ? List.of() : List.copyOf(added);
        removed = removed == null ? List.of() : List.copyOf(removed);
    }
}
