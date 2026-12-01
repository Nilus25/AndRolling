package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class ReseedOfficialWatchlistsUseCase {
    private final UserRepository userRepository;
    private final SeedOfficialWatchlistsUseCase seedOfficialWatchlistsUseCase;

    public ReseedOfficialWatchlistsUseCase(
            UserRepository userRepository,
            SeedOfficialWatchlistsUseCase seedOfficialWatchlistsUseCase
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.seedOfficialWatchlistsUseCase = Objects.requireNonNull(seedOfficialWatchlistsUseCase);
    }

    public void execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        seedOfficialWatchlistsUseCase.execute();
    }
}
