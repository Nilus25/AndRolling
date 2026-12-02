package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.Set;

public final class AdminAuthorization {
    private AdminAuthorization() {
    }

    public static User requireAdmin(UserRepository userRepository, UserId actorId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        if (!actor.isAdmin()) {
            throw new ForbiddenException("Admin privileges required");
        }
        return actor;
    }

    static User findOrCreateCurator(UserRepository userRepository, Instant now) {
        return userRepository.findByName(SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME)
                .orElseGet(() -> userRepository.save(new User(
                        UserId.random(),
                        SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME,
                        null,
                        Set.of(),
                        null,
                        null,
                        now,
                        QueryFlavor.NETFLIX_AND_CHILL,
                        0,
                        UserRole.USER
                )));
    }

    static boolean isSystemCurator(User user) {
        return SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME.equals(user.name());
    }

    static Watchlist requireOfficialWatchlist(WatchlistRepository watchlistRepository, WatchlistId watchlistId) {
        Watchlist watchlist = watchlistRepository.findById(watchlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found: " + watchlistId.value()));
        if (!watchlist.official()) {
            throw new ForbiddenException("Target watchlist is not an official catalog watchlist");
        }
        return watchlist;
    }
}
