package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.SyncReport;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class TriggerCatalogSyncAdminUseCase {
    private final UserRepository userRepository;
    private final SyncMediaCatalogUseCase syncMediaCatalogUseCase;

    public TriggerCatalogSyncAdminUseCase(
            UserRepository userRepository,
            SyncMediaCatalogUseCase syncMediaCatalogUseCase
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.syncMediaCatalogUseCase = Objects.requireNonNull(
                syncMediaCatalogUseCase, "syncMediaCatalogUseCase must not be null");
    }

    public SyncReport execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        return syncMediaCatalogUseCase.execute();
    }
}
