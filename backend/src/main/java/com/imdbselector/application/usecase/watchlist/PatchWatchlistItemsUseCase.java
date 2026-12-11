package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class PatchWatchlistItemsUseCase {
    private final BatchAddWatchlistItemsUseCase batchAddItems;
    private final BatchRemoveWatchlistItemsUseCase batchRemoveItems;
    private final TransactionPort transactionPort;

    public PatchWatchlistItemsUseCase(
            BatchAddWatchlistItemsUseCase batchAddItems,
            BatchRemoveWatchlistItemsUseCase batchRemoveItems,
            TransactionPort transactionPort
    ) {
        this.batchAddItems = Objects.requireNonNull(batchAddItems);
        this.batchRemoveItems = Objects.requireNonNull(batchRemoveItems);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public BatchWatchlistItemsResult execute(
            UserId actorId,
            WatchlistId watchlistId,
            List<MediaId> addIds,
            List<MediaId> removeIds
    ) {
        List<MediaId> safeAdd = addIds == null ? List.of() : addIds;
        List<MediaId> safeRemove = removeIds == null ? List.of() : removeIds;
        if (safeAdd.isEmpty() && safeRemove.isEmpty()) {
            throw new IllegalArgumentException("add or remove must contain at least one mediaId");
        }
        return transactionPort.inTransaction(() -> {
            Set<MediaId> affected = new LinkedHashSet<>();
            int totalItems = 0;
            if (!safeRemove.isEmpty()) {
                BatchWatchlistItemsResult removeResult = batchRemoveItems.execute(actorId, watchlistId, safeRemove);
                affected.addAll(removeResult.affectedMediaIds());
                totalItems = removeResult.totalItems();
            }
            if (!safeAdd.isEmpty()) {
                BatchWatchlistItemsResult addResult = batchAddItems.execute(actorId, watchlistId, safeAdd);
                affected.addAll(addResult.affectedMediaIds());
                totalItems = addResult.totalItems();
            }
            return new BatchWatchlistItemsResult(watchlistId, new ArrayList<>(affected), totalItems);
        });
    }
}
