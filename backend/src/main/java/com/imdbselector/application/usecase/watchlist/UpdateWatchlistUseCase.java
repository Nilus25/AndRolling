package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.ResolutionResult;
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier;
import com.imdbselector.application.usecase.catalog.CsvPersonalDataApplier.PersonalDataSummary;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase.ImportResult;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class UpdateWatchlistUseCase {
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public UpdateWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            CsvWatchlistParserPort csvParser,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, userRepository, null, csvParser, null, null, transactionPort, clock);
    }

    public UpdateWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, userRepository, null, csvParser, catalogLookup, null, transactionPort, clock);
    }

    public UpdateWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(watchlistRepository, mediaItemRepository, userRepository, reviewRepository, csvParser, catalogLookup, null, transactionPort, clock);
    }

    public UpdateWatchlistUseCase(
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.reviewRepository = reviewRepository;
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
        this.enrichmentRepository = enrichmentRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public Watchlist execute(UserId actorId, WatchlistId watchlistId, InputStream csvStream) {
        return execute(actorId, watchlistId, csvStream, Set.of(), Set.of(), Set.of());
    }

    public Watchlist execute(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds,
            Set<MediaId> markSeenIds
    ) {
        return executeWithReport(actorId, watchlistId, csvStream, excludeAddedIds, keepRemovedIds, markSeenIds, true, false)
                .watchlist();
    }

    public ImportResult executeWithReport(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds,
            Set<MediaId> markSeenIds
    ) {
        return executeWithReport(actorId, watchlistId, csvStream, excludeAddedIds, keepRemovedIds, markSeenIds, true, false);
    }

    public ImportResult executeWithReport(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds,
            Set<MediaId> markSeenIds,
            boolean applyPersonalData
    ) {
        return executeWithReport(
                actorId, watchlistId, csvStream, excludeAddedIds, keepRemovedIds, markSeenIds, applyPersonalData, false);
    }

    public ImportResult executeWithReport(
            UserId actorId,
            WatchlistId watchlistId,
            InputStream csvStream,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds,
            Set<MediaId> markSeenIds,
            boolean applyPersonalData,
            boolean overwriteConflicts
    ) {
        Set<MediaId> safeExclude = excludeAddedIds == null ? Set.of() : excludeAddedIds;
        Set<MediaId> safeKeep = keepRemovedIds == null ? Set.of() : keepRemovedIds;
        Set<MediaId> safeMarkSeen = markSeenIds == null ? Set.of() : markSeenIds;

        if (catalogLookup != null) {
            CsvParseResult csvResult = csvParser.parseEntries(csvStream);
            WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                    mediaItemRepository,
                    catalogLookup,
                    enrichmentRepository,
                    csvResult,
                    CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
            );
            return transactionPort.inTransaction(() -> {
                Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
                UpdateOutcome outcome = applyUpdate(
                        actorId,
                        watchlist,
                        resolution.resolvedItems(),
                        csvResult.validEntries(),
                        safeExclude,
                        safeKeep,
                        safeMarkSeen,
                        applyPersonalData,
                        overwriteConflicts
                );
                WatchlistImportReport fullReport = resolution.report().withPersonalData(
                        outcome.summary().seenAdded(),
                        outcome.summary().ratingsAdded() + outcome.summary().ratingsUpdated(),
                        outcome.summary().reviewsAdded()
                );
                return new ImportResult(outcome.saved(), fullReport);
            });
        }

        List<MediaItem> parsed = csvParser.parse(csvStream);
        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            List<MediaItem> resolved = CatalogMediaResolution.resolveAndInsertMissing(mediaItemRepository, parsed);
            UpdateOutcome outcome = applyUpdate(
                    actorId, watchlist, resolved, List.of(), safeExclude, safeKeep, safeMarkSeen, false, false);
            return new ImportResult(outcome.saved(), new WatchlistImportReport(resolved.size(), 0, List.of()));
        });
    }

    private UpdateOutcome applyUpdate(
            UserId actorId,
            Watchlist watchlist,
            List<MediaItem> resolved,
            List<CsvWatchlistEntry> csvEntries,
            Set<MediaId> safeExclude,
            Set<MediaId> safeKeep,
            Set<MediaId> safeMarkSeen,
            boolean applyPersonalData,
            boolean overwriteConflicts
    ) {
        Set<MediaId> incomingIds = new LinkedHashSet<>(resolved.stream().map(MediaItem::id).toList());
        Set<MediaId> currentIds = new LinkedHashSet<>(watchlist.mediaItemIds());

        List<MediaId> finalIds = mergeIds(watchlist.mediaItemIds(), currentIds, incomingIds, safeExclude, safeKeep);
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        watchlist.replaceItems(finalIds, now);
        Watchlist saved = watchlistRepository.save(watchlist);

        if (!safeMarkSeen.isEmpty()) {
            userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
            for (MediaId seenId : safeMarkSeen) {
                if (incomingIds.contains(seenId) || currentIds.contains(seenId)) {
                    userRepository.addSeenMedia(actorId, seenId, now);
                }
            }
        }
        PersonalDataSummary summary = CsvPersonalDataApplier.apply(
                userRepository,
                reviewRepository,
                actorId,
                csvEntries,
                resolved,
                applyPersonalData,
                overwriteConflicts,
                false,
                now,
                today
        );
        return new UpdateOutcome(saved, summary);
    }

    public static List<MediaId> mergeIds(
            List<MediaId> currentOrder,
            Set<MediaId> currentIds,
            Set<MediaId> incomingIds,
            Set<MediaId> excludeAddedIds,
            Set<MediaId> keepRemovedIds
    ) {
        List<MediaId> finalIds = new ArrayList<>();
        for (MediaId existingId : currentOrder) {
            if (incomingIds.contains(existingId) || keepRemovedIds.contains(existingId)) {
                finalIds.add(existingId);
            }
        }
        for (MediaId incomingId : incomingIds) {
            if (!currentIds.contains(incomingId) && !excludeAddedIds.contains(incomingId)) {
                finalIds.add(incomingId);
            }
        }
        return finalIds;
    }

    private record UpdateOutcome(Watchlist saved, PersonalDataSummary summary) {
    }
}
