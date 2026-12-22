package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistQueryReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistSetOperations;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PreviewWatchlistOperationUseCase {
    public static final int MAX_PREVIEW_ITEMS = 5_000;
    private static final int HYDRATION_CHUNK_SIZE = 1_000;

    private final WatchlistOperationSourceResolver sourceResolver;
    private final MediaItemRepository mediaItemRepository;

    public PreviewWatchlistOperationUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                null,
                null,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public PreviewWatchlistOperationUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                null,
                null,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public PreviewWatchlistOperationUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistSubscriptionRepository subscriptionRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            VirtualWatchlistReadPort virtualWatchlistReadPort,
            WatchlistQueryReadPort watchlistQueryReadPort,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            MediaFilterLookupPort mediaFilterLookupPort,
            LiveWatchlistResolver liveWatchlistResolver,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.sourceResolver = new WatchlistOperationSourceResolver(
                watchlistRepository,
                subscriptionRepository,
                friendshipRepository,
                directShareRepository,
                virtualWatchlistReadPort,
                watchlistQueryReadPort,
                mediaItemRepository,
                userRepository,
                reviewRepository,
                mediaFilterLookupPort,
                liveWatchlistResolver,
                listReferenceResolver,
                defaultWatchRegion,
                scoreSourcePreference
        );
    }

    public WatchlistOperationPreview execute(UserId actorId, WatchlistOperationCommand command) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required to preview watchlist operations");
        }
        Objects.requireNonNull(command, "command must not be null");

        WatchlistOperationSourceResolver.ResolvedOperation resolved = sourceResolver.resolve(actorId, command);
        List<MediaId> existingTargetIds = List.of();
        if (command.destination() instanceof OperationDestination.ExistingWatchlist existing) {
            Watchlist target = sourceResolver.authorizeExistingTarget(actorId, existing.watchlistId());
            existingTargetIds = target.mediaItemIds();
        }

        WatchlistSetOperations.DiffResult diff =
                WatchlistSetOperations.diffAgainstTarget(resolved.candidates(), existingTargetIds);
        int newCount = diff.newIds().size();
        int duplicateCount = diff.duplicateIds().size();
        boolean truncated = resolved.resultTruncated() || (newCount + duplicateCount) > MAX_PREVIEW_ITEMS;

        int newLimit = Math.min(newCount, MAX_PREVIEW_ITEMS);
        int remainingBudget = Math.max(0, MAX_PREVIEW_ITEMS - newLimit);
        int dupLimit = Math.min(duplicateCount, remainingBudget);

        List<MediaId> newSlice = diff.newIds().subList(0, newLimit);
        List<MediaId> dupSlice = diff.duplicateIds().subList(0, dupLimit);

        List<MediaId> idsToHydrate = new ArrayList<>(newSlice.size() + dupSlice.size());
        idsToHydrate.addAll(newSlice);
        idsToHydrate.addAll(dupSlice);
        Map<MediaId, MediaItem> hydratedById = loadMediaById(idsToHydrate);

        return new WatchlistOperationPreview(
                command.spec().mode(),
                resolved.sourceACount(),
                resolved.sourceBCount(),
                resolved.candidates().size(),
                newCount,
                duplicateCount,
                truncated,
                mapOrdered(newSlice, hydratedById),
                mapOrdered(dupSlice, hydratedById)
        );
    }

    private Map<MediaId, MediaItem> loadMediaById(List<MediaId> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<MediaId, MediaItem> byId = new LinkedHashMap<>(ids.size());
        for (int start = 0; start < ids.size(); start += HYDRATION_CHUNK_SIZE) {
            int end = Math.min(start + HYDRATION_CHUNK_SIZE, ids.size());
            List<MediaItem> batch = mediaItemRepository.findByIds(ids.subList(start, end));
            for (MediaItem item : batch) {
                byId.put(item.id(), item);
            }
        }
        return byId;
    }

    private static List<MediaItem> mapOrdered(List<MediaId> ids, Map<MediaId, MediaItem> byId) {
        List<MediaItem> result = new ArrayList<>(ids.size());
        for (MediaId id : ids) {
            MediaItem item = byId.get(id);
            if (item != null) {
                result.add(item);
            }
        }
        return result;
    }
}
