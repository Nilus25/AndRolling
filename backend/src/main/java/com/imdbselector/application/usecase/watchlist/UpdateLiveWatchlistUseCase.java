package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class UpdateLiveWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final FriendshipRepository friendshipRepository;
    private final WatchlistDirectShareRepository directShareRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final UserRepository userRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public UpdateLiveWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            UserRepository userRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.friendshipRepository = friendshipRepository;
        this.directShareRepository = directShareRepository;
        this.pinRepository = pinRepository;
        this.tagRepository = tagRepository;
        this.userRepository = Objects.requireNonNull(userRepository);
        this.liveWatchlistResolver = Objects.requireNonNull(liveWatchlistResolver);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistSummary execute(
            UserId actorId,
            WatchlistId watchlistId,
            LiveWatchlistOperator operator,
            List<String> rawSources
    ) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to update a live-linked watchlist");
        }
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Objects.requireNonNull(operator, "operator must not be null");
        if (rawSources == null || rawSources.isEmpty()) {
            throw new IllegalArgumentException("Live-linked watchlist requires source watchlists");
        }
        List<LiveWatchlistSource> parsedSources = new ArrayList<>(rawSources.size());
        for (String raw : rawSources) {
            WatchlistTarget target = WatchlistTarget.parse(raw);
            LiveWatchlistSource source = LiveWatchlistSource.fromTarget(target);
            if (source instanceof LiveWatchlistSource.Persisted persisted && persisted.watchlistId().equals(watchlistId)) {
                throw new IllegalArgumentException("A live-linked watchlist cannot reference itself");
            }
            parsedSources.add(source);
        }
        LiveWatchlistDefinition newDefinition = new LiveWatchlistDefinition(operator, parsedSources);

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            if (!watchlist.isLiveLinked()) {
                throw new IllegalArgumentException("Watchlist is not live-linked");
            }
            for (LiveWatchlistSource source : newDefinition.sources()) {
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
            watchlist.updateLiveDefinition(newDefinition, clock.instant());
            Watchlist saved = watchlistRepository.save(watchlist);

            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            boolean pinned = pinRepository != null && pinRepository.findPinnedWatchlistIds(actorId).contains(saved.id());
            List<Tag> tags = tagRepository == null
                    ? List.of()
                    : tagRepository.findTagsByWatchlistIds(List.of(saved.id())).getOrDefault(saved.id(), List.of());
            List<TagLink> tagLinks = tagRepository == null
                    ? List.of()
                    : tagRepository.findTagLinksByWatchlistIds(List.of(saved.id())).getOrDefault(saved.id(), List.of());
            LiveWatchlistResolver.ResolvedLiveWatchlist resolved = liveWatchlistResolver.resolve(newDefinition, actorId);
            int itemCount = liveWatchlistResolver.countItems(resolved, newDefinition, actorId);
            return WatchlistSummary.from(saved, true, ownerName, pinned, tags, tagLinks)
                    .withLiveMetadata(
                            newDefinition.operator(),
                            resolved.sourceViews(),
                            itemCount,
                            resolved.unavailableSourceCount()
                    );
        });
    }
}
