package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.OfficialCatalogSourcePort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class SeedOfficialWatchlistsUseCase {
    public static final String OFFICIAL_CURATOR_USERNAME = "AndRolling";

    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final OfficialCatalogSourcePort officialCatalogSourcePort;
    private final MediaCatalogLookupPort catalogLookup;
    private final boolean externalCatalogConfigured;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public SeedOfficialWatchlistsUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            OfficialCatalogSourcePort officialCatalogSourcePort,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this(
                userRepository,
                watchlistRepository,
                mediaItemRepository,
                csvParser,
                officialCatalogSourcePort,
                null,
                false,
                transactionPort,
                clock
        );
    }

    public SeedOfficialWatchlistsUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            MediaItemRepository mediaItemRepository,
            CsvWatchlistParserPort csvParser,
            OfficialCatalogSourcePort officialCatalogSourcePort,
            MediaCatalogLookupPort catalogLookup,
            boolean externalCatalogConfigured,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.officialCatalogSourcePort = Objects.requireNonNull(officialCatalogSourcePort);
        this.catalogLookup = catalogLookup;
        this.externalCatalogConfigured = externalCatalogConfigured;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void execute() {
        List<OfficialCatalogSourcePort.OfficialWatchlistSource> sources = officialCatalogSourcePort.loadOfficialWatchlists();
        List<ParsedOfficialCsv> parsedCsvs = new ArrayList<>(sources.size());
        Set<ImdbId> allImdbIds = new LinkedHashSet<>();

        for (OfficialCatalogSourcePort.OfficialWatchlistSource source : sources) {
            CsvParseResult parseResult = csvParser.parseEntries(new ByteArrayInputStream(source.csvBytes()));
            List<MediaItem> items = parseResult.validEntries().stream()
                    .map(CsvWatchlistEntry::seedItem)
                    .filter(Objects::nonNull)
                    .toList();
            for (MediaItem item : items) {
                if (item.imdbId() != null) {
                    allImdbIds.add(item.imdbId());
                }
            }
            parsedCsvs.add(new ParsedOfficialCsv(source.name().trim(), items));
        }

        transactionPort.inTransaction(() -> {
            Instant now = clock.instant();
            User curator = userRepository.findByName(OFFICIAL_CURATOR_USERNAME)
                    .orElseGet(() -> userRepository.save(createCuratorUser(now)));

            Map<ImdbId, MediaItem> existingByImdbId = new LinkedHashMap<>();
            if (!allImdbIds.isEmpty()) {
                for (MediaItem existing : mediaItemRepository.findByImdbIds(allImdbIds)) {
                    if (existing.imdbId() != null) {
                        existingByImdbId.putIfAbsent(existing.imdbId(), existing);
                    }
                }
            }

            Map<ImdbId, MediaItem> newlyAddedByImdbId = new LinkedHashMap<>();
            List<MediaItem> missingItems = new ArrayList<>();
            List<ResolvedOfficialWatchlist> resolvedWatchlists = new ArrayList<>(parsedCsvs.size());

            for (ParsedOfficialCsv parsedCsv : parsedCsvs) {
                Set<MediaId> ids = new LinkedHashSet<>();
                for (MediaItem candidate : parsedCsv.items()) {
                    ImdbId imdbId = candidate.imdbId();
                    MediaItem resolved;
                    if (imdbId != null && existingByImdbId.containsKey(imdbId)) {
                        resolved = existingByImdbId.get(imdbId);
                    } else if (imdbId != null && newlyAddedByImdbId.containsKey(imdbId)) {
                        resolved = newlyAddedByImdbId.get(imdbId);
                    } else if (externalCatalogConfigured && catalogLookup != null && imdbId != null) {
                        LookupOutcome outcome = catalogLookup.lookupByImdbId(imdbId);
                        if (outcome instanceof LookupOutcome.Found found) {
                            resolved = found.item();
                            newlyAddedByImdbId.put(imdbId, resolved);
                            missingItems.add(resolved);
                        } else {
                            continue;
                        }
                    } else {
                        if (imdbId != null) {
                            newlyAddedByImdbId.put(imdbId, candidate);
                        }
                        missingItems.add(candidate);
                        resolved = candidate;
                    }
                    ids.add(resolved.id());
                }
                resolvedWatchlists.add(new ResolvedOfficialWatchlist(parsedCsv.name(), new ArrayList<>(ids)));
            }

            if (!missingItems.isEmpty()) {
                mediaItemRepository.insertMissing(missingItems);
            }

            for (ResolvedOfficialWatchlist parsed : resolvedWatchlists) {
                Optional<Watchlist> existingOpt = watchlistRepository.findByOwnerAndName(curator.id(), parsed.name());
                if (existingOpt.isEmpty()) {
                    watchlistRepository.save(Watchlist.createOfficial(curator.id(), parsed.name(), parsed.ids(), now));
                } else {
                    Watchlist existing = existingOpt.get();
                    if (!existing.official()
                            || existing.visibility() != WatchlistVisibility.PUBLIC
                            || existing.shareCode() != null) {
                        Watchlist promoted = new Watchlist(
                                existing.id(),
                                curator.id(),
                                existing.name(),
                                WatchlistVisibility.PUBLIC,
                                null,
                                parsed.ids(),
                                existing.createdAt(),
                                now,
                                true,
                                null
                        );
                        watchlistRepository.save(promoted);
                    } else if (!existing.mediaItemIds().equals(parsed.ids())) {
                        existing.replaceOfficialItems(parsed.ids(), now);
                        watchlistRepository.save(existing);
                    }
                }
            }
            return null;
        });
    }

    private static User createCuratorUser(Instant createdAt) {
        return User.builder(UserId.random(), OFFICIAL_CURATOR_USERNAME)
                .createdAt(createdAt)
                .build();
    }

    private record ParsedOfficialCsv(String name, List<MediaItem> items) {
    }

    private record ResolvedOfficialWatchlist(String name, List<MediaId> ids) {
    }
}
