package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.OfficialCatalogSourcePort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Idempotently seeds official public watchlists under the non-loginable AndRolling curator account.
 */
public final class SeedOfficialWatchlistsUseCase {
    public static final String OFFICIAL_CURATOR_USERNAME = "AndRolling";

    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final MediaItemRepository mediaItemRepository;
    private final CsvWatchlistParserPort csvParser;
    private final OfficialCatalogSourcePort officialCatalogSourcePort;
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
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.officialCatalogSourcePort = Objects.requireNonNull(officialCatalogSourcePort);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void execute() {
        List<OfficialCatalogSourcePort.OfficialWatchlistSource> sources = officialCatalogSourcePort.loadOfficialWatchlists();
        List<ParsedOfficialWatchlist> parsedSources = new ArrayList<>(sources.size());
        for (OfficialCatalogSourcePort.OfficialWatchlistSource source : sources) {
            List<MediaItem> items = csvParser.parse(new ByteArrayInputStream(source.csvBytes()));
            List<ImdbId> ids = new ArrayList<>(new LinkedHashSet<>(items.stream().map(MediaItem::imdbId).toList()));
            parsedSources.add(new ParsedOfficialWatchlist(source.name().trim(), items, ids));
        }

        transactionPort.inTransaction(() -> {
            Instant now = clock.instant();
            User curator = userRepository.findByName(OFFICIAL_CURATOR_USERNAME)
                    .orElseGet(() -> userRepository.save(createCuratorUser(now)));

            for (ParsedOfficialWatchlist parsed : parsedSources) {
                mediaItemRepository.upsertAll(parsed.items());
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
                                true
                        );
                        watchlistRepository.save(promoted);
                    } else if (!existing.mediaItemIds().equals(parsed.ids())) {
                        existing.replaceItems(parsed.ids(), now);
                        watchlistRepository.save(existing);
                    }
                }
            }
            return null;
        });
    }

    private static User createCuratorUser(Instant createdAt) {
        return new User(
                UserId.random(),
                OFFICIAL_CURATOR_USERNAME,
                null,
                Set.of(),
                null,
                null,
                createdAt,
                QueryFlavor.NETFLIX_AND_CHILL,
                0
        );
    }

    private record ParsedOfficialWatchlist(String name, List<MediaItem> items, List<ImdbId> ids) {
    }
}
