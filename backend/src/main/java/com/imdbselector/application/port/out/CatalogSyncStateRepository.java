package com.imdbselector.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CatalogSyncStateRepository {

    record SyncState(String feedName, int nextPage, Instant lastRunAt) {
    }

    Optional<SyncState> findByFeedName(String feedName);

    List<SyncState> findAll();

    void save(SyncState state);
}
