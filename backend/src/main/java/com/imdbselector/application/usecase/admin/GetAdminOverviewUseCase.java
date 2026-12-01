package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;

import java.util.List;
import java.util.Objects;

public final class GetAdminOverviewUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;

    public GetAdminOverviewUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
    }

    public AdminOverview execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        List<UserRepository.AdminUserSummary> users = userRepository.findAllAdminSummaries();
        long totalAdmins = userRepository.countByRole(UserRole.ADMIN);
        long totalWatchlists = watchlistRepository.countAll();
        long officialWatchlists = watchlistRepository.countOfficial();
        long totalMediaItems = mediaItemRepository.countAll();
        return new AdminOverview(
                users.size(),
                totalAdmins,
                totalWatchlists,
                officialWatchlists,
                totalMediaItems
        );
    }
}
