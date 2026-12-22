package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class CreateLiveWatchlistUseCase {
    private static final int MAX_ACTIVE_LISTS_PER_USER = 200;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SHARE_CODE_BYTES = 12;

    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final UserRepository userRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public CreateLiveWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            UserRepository userRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.userRepository = Objects.requireNonNull(userRepository);
        this.liveWatchlistResolver = Objects.requireNonNull(liveWatchlistResolver);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistSummary execute(
            UserId actorId,
            String name,
            LiveWatchlistOperator operator,
            List<String> rawSources,
            WatchlistVisibility visibility
    ) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to create a live-linked watchlist");
        }
        String validatedName = WatchlistName.of(name).value();
        Objects.requireNonNull(operator, "operator must not be null");
        if (rawSources == null || rawSources.isEmpty()) {
            throw new IllegalArgumentException("Live-linked watchlist requires source watchlists");
        }
        List<LiveWatchlistSource> parsedSources = new ArrayList<>(rawSources.size());
        for (String raw : rawSources) {
            WatchlistTarget target = WatchlistTarget.parse(raw);
            parsedSources.add(LiveWatchlistSource.fromTarget(target));
        }
        LiveWatchlistDefinition definition = new LiveWatchlistDefinition(operator, parsedSources);
        WatchlistVisibility effectiveVisibility = visibility == null ? WatchlistVisibility.PRIVATE : visibility;

        return transactionPort.inTransaction(() -> {
            List<Watchlist> existingOwned = watchlistRepository.findByOwner(actorId);
            if (existingOwned.size() >= MAX_ACTIVE_LISTS_PER_USER) {
                throw new DuplicateResourceException(
                        "Maximum number of watchlists (" + MAX_ACTIVE_LISTS_PER_USER + ") reached");
            }
            if (watchlistRepository.findByOwnerAndName(actorId, validatedName).isPresent()) {
                throw new DuplicateResourceException("Watchlist already exists: " + validatedName);
            }

            validateAccessibleStaticSources(actorId, definition);

            Instant now = clock.instant();
            Watchlist created = Watchlist.createLiveLinked(
                    actorId,
                    validatedName,
                    definition,
                    effectiveVisibility,
                    now
            );
            if (effectiveVisibility == WatchlistVisibility.PUBLIC) {
                created.changeVisibility(WatchlistVisibility.PUBLIC, generateUniqueShareCode(), now);
            }
            Watchlist saved = watchlistRepository.save(created);
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            LiveWatchlistResolver.ResolvedLiveWatchlist resolved = liveWatchlistResolver.resolve(definition, actorId);
            int itemCount = liveWatchlistResolver.countItems(resolved, definition, actorId);
            return WatchlistSummary.from(saved, true, ownerName, false, List.of(), List.of())
                    .withLiveMetadata(
                            definition.operator(),
                            resolved.sourceViews(),
                            itemCount,
                            resolved.unavailableSourceCount()
                    );
        });
    }

    private void validateAccessibleStaticSources(UserId actorId, LiveWatchlistDefinition definition) {
        for (LiveWatchlistSource source : definition.sources()) {
            if (source instanceof LiveWatchlistSource.Persisted persisted) {
                Watchlist candidate = WatchlistAccess.findViewableOrThrow(
                        watchlistRepository,
                        friendshipRepository,
                        directShareRepository,
                        actorId,
                        persisted.watchlistId()
                );
                if (candidate.isLiveLinked()) {
                    throw new IllegalArgumentException(
                            "Live-linked watchlists cannot use another live-linked watchlist as a source");
                }
            }
        }
    }

    private String generateUniqueShareCode() {
        for (int attempt = 0; attempt < 3; attempt++) {
            byte[] bytes = new byte[SHARE_CODE_BYTES];
            RANDOM.nextBytes(bytes);
            String candidate = HexFormat.of().formatHex(bytes);
            if (watchlistRepository.findByShareCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate a unique share code");
    }
}
