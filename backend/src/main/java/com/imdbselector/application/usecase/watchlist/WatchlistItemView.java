package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;

public record WatchlistItemView(MediaItem item, boolean seen, boolean inProgress) {
    public WatchlistItemView(MediaItem item, boolean seen) {
        this(item, seen, false);
    }
}
