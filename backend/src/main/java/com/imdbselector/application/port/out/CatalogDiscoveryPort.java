package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;

import java.util.List;

public interface CatalogDiscoveryPort {
    List<MediaItem> discoverPage(String feedName, int page, int minVotes);
}
