package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.CreateEmptyWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RemoveWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.SyncMediaWatchlistMembershipUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class F21SearchAndBuilderUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void searchMediaCatalog_guestSkipsTmdbAndAuthDeduplicatesAndRanks() {
        UserId userId = UserId.random();
        MediaId localMatrixId = MediaId.random();
        WatchlistId ownedListId = WatchlistId.random();

        CatalogSearchReadPort localPort = new CatalogSearchReadPort() {
            @Override
            public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
                return new LocalBrowsePage(List.of(), false);
            }

            @Override
            public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
                if ("unknown".equals(query)) {
                    return List.of();
                }
                return List.of(
                        new LocalSearchHit(
                                localMatrixId,
                                603L,
                                MediaType.MOVIE,
                                "The Matrix",
                                "The Matrix",
                                "Lana Wachowski",
                                1999,
                                136,
                                "/matrix.jpg",
                                new BigDecimal("8.7"),
                                new BigDecimal("8.2"),
                                null,
                                0,
                                new BigDecimal("95.0"),
                                "Neo awakens.",
                                List.of("Action", "Sci-Fi"),
                                null
                        )
                );
            }

            @Override
            public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(
                    UserId ownerId,
                    Collection<MediaId> mediaIds
            ) {
                return Map.of(localMatrixId, List.of(ownedListId));
            }

            @Override
            public Map<MediaId, BigDecimal> findUserRatings(UserId ownerId, Collection<MediaId> mediaIds) {
                return Map.of(localMatrixId, new BigDecimal("9.5"));
            }
        };

        AtomicInteger tmdbCalls = new AtomicInteger();
        MediaCatalogLookupPort lookupPort = new StubCatalogLookupPort() {
            @Override
            public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
                tmdbCalls.incrementAndGet();
                return List.of(
                        new CatalogSearchHit(
                                603L,
                                MediaType.MOVIE,
                                "The Matrix (TMDB Dup)",
                                null,
                                1999,
                                "/dup.jpg",
                                new BigDecimal("8.2"),
                                new BigDecimal("120.0"),
                                "Dup"
                        ),
                        new CatalogSearchHit(
                                604L,
                                MediaType.MOVIE,
                                "Matrix",
                                null,
                                2021,
                                "/exact.jpg",
                                new BigDecimal("6.8"),
                                new BigDecimal("50.0"),
                                "Exact title"
                        )
                );
            }
        };

        SearchMediaCatalogUseCase useCase = new SearchMediaCatalogUseCase(localPort, lookupPort);

        SearchMediaCatalogUseCase.SearchResponse guestResponse = useCase.execute(null, "matrix", 10);
        assertFalse(guestResponse.tmdbIncluded());
        assertEquals(0, tmdbCalls.get());
        assertEquals(1, guestResponse.items().size());
        assertEquals(localMatrixId, guestResponse.items().getFirst().mediaId());
        assertEquals("Lana Wachowski", guestResponse.items().getFirst().director());
        assertEquals(136, guestResponse.items().getFirst().runtimeMinutes());
        assertNull(guestResponse.items().getFirst().userRating());

        SearchMediaCatalogUseCase.SearchResponse localFirstAuthResponse = useCase.execute(userId, "matrix", 10);
        assertFalse(localFirstAuthResponse.tmdbIncluded());
        assertEquals(0, tmdbCalls.get());
        assertEquals(1, localFirstAuthResponse.items().size());
        assertEquals(136, localFirstAuthResponse.items().getFirst().runtimeMinutes());
        assertEquals(new BigDecimal("9.5"), localFirstAuthResponse.items().getFirst().userRating());

        SearchMediaCatalogUseCase.SearchResponse explicitTmdbResponse = useCase.execute(
                userId, "matrix", CatalogSearchReadPort.MediaTypeFilter.ALL, true, 10);
        assertTrue(explicitTmdbResponse.tmdbIncluded());
        assertEquals(1, tmdbCalls.get());
        assertEquals(2, explicitTmdbResponse.items().size());
        assertEquals("Matrix", explicitTmdbResponse.items().getFirst().title());
        assertFalse(explicitTmdbResponse.items().getFirst().inLocalCatalog());
        assertEquals("The Matrix", explicitTmdbResponse.items().get(1).title());
        assertTrue(explicitTmdbResponse.items().get(1).inLocalCatalog());
        assertEquals(List.of(ownedListId), explicitTmdbResponse.items().get(1).inOwnedWatchlistIds());

        SearchMediaCatalogUseCase.SearchResponse fallbackResponse = useCase.execute(
                userId, "unknown", CatalogSearchReadPort.MediaTypeFilter.ALL, false, 10);
        assertTrue(fallbackResponse.tmdbIncluded());
        assertEquals(2, tmdbCalls.get());
        assertEquals(2, fallbackResponse.items().size());
    }

    @Test
    void searchMediaCatalog_prioritizesWholeWordAndTreatsNullPopularityAsZero() {
        CatalogSearchReadPort localPort = new CatalogSearchReadPort() {
            @Override
            public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
                return new LocalBrowsePage(List.of(), false);
            }

            @Override
            public LocalBrowsePage searchLocalCatalog(String query, MediaTypeFilter typeFilter, int offset, int limit) {
                return new LocalBrowsePage(
                        List.of(
                                new LocalSearchHit(
                                        MediaId.random(), 9806L, MediaType.MOVIE, "The Incredibles", "The Incredibles",
                                        2004, null, new BigDecimal("8.0"), new BigDecimal("7.7"),
                                        null, 0, new BigDecimal("120.0"), null, List.of("Animation")
                                ),
                                new LocalSearchHit(
                                        MediaId.random(), 9999L, MediaType.MOVIE, "Redemption Null", "Redemption Null",
                                        2020, null, null, null,
                                        null, 0, null, null, List.of()
                                ),
                                new LocalSearchHit(
                                        MediaId.random(), 110L, MediaType.MOVIE, "Three Colors: Red", "Trois couleurs : Rouge",
                                        1994, null, new BigDecimal("8.1"), new BigDecimal("8.0"),
                                        null, 0, new BigDecimal("18.5"), null, List.of("Drama")
                                ),
                                new LocalSearchHit(
                                        MediaId.random(), 8888L, MediaType.MOVIE, "Redemption Scored", "Redemption Scored",
                                        2021, null, null, null,
                                        null, 0, new BigDecimal("5.0"), null, List.of()
                                )
                        ),
                        true
                );
            }

            @Override
            public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
                return searchLocalCatalog(query, typeFilter, 0, limit).hits();
            }

            @Override
            public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(
                    UserId ownerId,
                    Collection<MediaId> mediaIds
            ) {
                return Map.of();
            }
        };

        MediaCatalogLookupPort emptyLookup = new StubCatalogLookupPort() {
        };

        SearchMediaCatalogUseCase useCase = new SearchMediaCatalogUseCase(localPort, emptyLookup);
        SearchMediaCatalogUseCase.SearchResponse guestResponse = useCase.execute(
                null, "Red", CatalogSearchReadPort.MediaTypeFilter.ALL, false, 0, 24);

        assertTrue(guestResponse.hasMore());
        assertEquals(24, guestResponse.nextOffset());
        assertEquals(
                List.of("The Incredibles", "Redemption Null", "Three Colors: Red", "Redemption Scored"),
                guestResponse.items().stream().map(SearchMediaCatalogUseCase.CatalogSearchItem::title).toList()
        );

        MediaCatalogLookupPort tmdbLookup = new StubCatalogLookupPort() {
            @Override
            public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
                return List.of(
                        new CatalogSearchHit(
                                123456L, MediaType.MOVIE, "Red", "Red", 2010,
                                "/red.jpg", new BigDecimal("7.0"), new BigDecimal("40.0"), "Exact TMDB match"
                        )
                );
            }
        };
        SearchMediaCatalogUseCase mergedUseCase = new SearchMediaCatalogUseCase(localPort, tmdbLookup);
        SearchMediaCatalogUseCase.SearchResponse mergedResponse = mergedUseCase.execute(
                UserId.random(), "Red", CatalogSearchReadPort.MediaTypeFilter.ALL, true, 0, 24);

        assertEquals(
                List.of("Red", "Three Colors: Red", "Redemption Scored", "Redemption Null", "The Incredibles"),
                mergedResponse.items().stream().map(SearchMediaCatalogUseCase.CatalogSearchItem::title).toList()
        );
    }

    @Test
    void searchMediaCatalog_preservesFranchiseOrderSkipsTmdbOnScopedQueriesAndRespectsTypeFilter() {
        UserId userId = UserId.random();
        CatalogSearchReadPort localPort = new CatalogSearchReadPort() {
            @Override
            public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
                return new LocalBrowsePage(List.of(), false);
            }

            @Override
            public LocalBrowsePage searchLocalCatalog(
                    String query,
                    MediaTypeFilter typeFilter,
                    CatalogFilterContext filterContext,
                    int offset,
                    int limit
            ) {
                if ("collection: LotR".equals(query)) {
                    return new LocalBrowsePage(
                            List.of(
                                    new LocalSearchHit(
                                            MediaId.random(), 120L, MediaType.MOVIE, "The Fellowship of the Ring",
                                            null, 2001, null, null, null, null, 0, new BigDecimal("50.0"), null, List.of()
                                    ),
                                    new LocalSearchHit(
                                            MediaId.random(), 121L, MediaType.MOVIE, "The Two Towers",
                                            null, 2002, null, null, null, null, 0, new BigDecimal("90.0"), null, List.of()
                                    )
                            ),
                            false
                    );
                }
                if ("director: Unknown".equals(query)) {
                    return new LocalBrowsePage(List.of(), false);
                }
                return new LocalBrowsePage(
                        List.of(
                                new LocalSearchHit(
                                        MediaId.random(), 101L, MediaType.MOVIE, "Dune", null, 2021,
                                        null, null, null, null, 0, new BigDecimal("40.0"), null, List.of(), 0
                                ),
                                new LocalSearchHit(
                                        MediaId.random(), 102L, MediaType.MOVIE, "Dune Messiah", null, 2026,
                                        null, null, null, null, 0, new BigDecimal("20.0"), null, List.of(), 1
                                )
                        ),
                        false
                );
            }

            @Override
            public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
                return List.of();
            }

            @Override
            public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(
                    UserId ownerId,
                    Collection<MediaId> mediaIds
            ) {
                return Map.of();
            }
        };

        AtomicInteger tmdbCalls = new AtomicInteger();
        AtomicInteger movieFlags = new AtomicInteger();
        AtomicInteger tvFlags = new AtomicInteger();
        MediaCatalogLookupPort lookupPort = new StubCatalogLookupPort() {
            @Override
            public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
                tmdbCalls.incrementAndGet();
                if (scope.includesMovies()) {
                    movieFlags.incrementAndGet();
                }
                if (scope.includesSeries()) {
                    tvFlags.incrementAndGet();
                }
                return List.of(
                        new CatalogSearchHit(
                                999L, MediaType.MOVIE, "Dune", "Dune", 1984,
                                null, new BigDecimal("6.3"), new BigDecimal("80.0"), "1984"
                        )
                );
            }
        };

        SearchMediaCatalogUseCase useCase = new SearchMediaCatalogUseCase(localPort, lookupPort);

        SearchMediaCatalogUseCase.SearchResponse franchiseResponse = useCase.execute(
                userId, "collection: LotR", CatalogSearchReadPort.MediaTypeFilter.ALL, true, 0, 24);
        assertEquals(
                List.of("The Fellowship of the Ring", "The Two Towers"),
                franchiseResponse.items().stream().map(SearchMediaCatalogUseCase.CatalogSearchItem::title).toList()
        );
        assertFalse(franchiseResponse.tmdbIncluded());
        assertEquals(0, tmdbCalls.get());

        SearchMediaCatalogUseCase.SearchResponse emptyScopedResponse = useCase.execute(
                userId, "director: Unknown", CatalogSearchReadPort.MediaTypeFilter.ALL, false, 0, 24);
        assertFalse(emptyScopedResponse.tmdbIncluded());
        assertEquals(0, tmdbCalls.get());

        SearchMediaCatalogUseCase.SearchResponse movieOnlyResponse = useCase.execute(
                userId, "Dune", CatalogSearchReadPort.MediaTypeFilter.MOVIE, true, 0, 2);
        assertEquals(1, tmdbCalls.get());
        assertEquals(1, movieFlags.get());
        assertEquals(0, tvFlags.get());
        assertTrue(movieOnlyResponse.hasMore());
        assertEquals(1, movieOnlyResponse.nextOffset());
        assertEquals(List.of("Dune", "Dune"), movieOnlyResponse.items().stream().map(SearchMediaCatalogUseCase.CatalogSearchItem::title).toList());
    }

    @Test
    void browseMediaCatalog_paginatesEnrichesAndValidatesBounds() {
        UserId userId = UserId.random();
        MediaId firstId = MediaId.random();
        WatchlistId ownedListId = WatchlistId.random();

        CatalogSearchReadPort localPort = new CatalogSearchReadPort() {
            @Override
            public LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit) {
                if (offset == 0) {
                    return new LocalBrowsePage(
                            List.of(
                                    new LocalSearchHit(
                                            firstId, 603L, MediaType.MOVIE, "The Matrix", "The Matrix",
                                            1999, "/matrix.jpg", new BigDecimal("8.7"), new BigDecimal("8.2"),
                                            null, 0, new BigDecimal("95.0"), "Neo awakens.", List.of("Action", "Sci-Fi")
                                    )
                            ),
                            true
                    );
                }
                return new LocalBrowsePage(List.of(), false);
            }

            @Override
            public List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit) {
                return List.of();
            }

            @Override
            public Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(
                    UserId ownerId,
                    Collection<MediaId> mediaIds
            ) {
                return Map.of(firstId, List.of(ownedListId));
            }
        };

        BrowseMediaCatalogUseCase useCase = new BrowseMediaCatalogUseCase(localPort);

        BrowseMediaCatalogUseCase.BrowseResponse guestPage =
                useCase.execute(null, CatalogSearchReadPort.MediaTypeFilter.MOVIE, 0, 1);
        assertTrue(guestPage.hasMore());
        assertEquals(1, guestPage.nextOffset());
        assertEquals(1, guestPage.items().size());
        assertTrue(guestPage.items().getFirst().inOwnedWatchlistIds().isEmpty());

        BrowseMediaCatalogUseCase.BrowseResponse authPage =
                useCase.execute(userId, CatalogSearchReadPort.MediaTypeFilter.ALL, 0, 24);
        assertTrue(authPage.hasMore());
        assertEquals(24, authPage.nextOffset());
        assertEquals(List.of(ownedListId), authPage.items().getFirst().inOwnedWatchlistIds());

        BrowseMediaCatalogUseCase.BrowseResponse endPage =
                useCase.execute(userId, CatalogSearchReadPort.MediaTypeFilter.ALL, 24, 24);
        assertFalse(endPage.hasMore());
        assertNull(endPage.nextOffset());
        assertTrue(endPage.items().isEmpty());

        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(userId, CatalogSearchReadPort.MediaTypeFilter.ALL, -1, 24)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(userId, CatalogSearchReadPort.MediaTypeFilter.ALL, 5001, 24)
        );
    }

    @Test
    void resolveTmdbMedia_persistsOnDemandAndReusesFreshCache() {
        UserId userId = UserId.random();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        AtomicInteger tmdbFetchCount = new AtomicInteger();

        MediaItem fetchedItem = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0133093"),
                603L,
                "The Matrix",
                "The Matrix",
                "Lana Wachowski",
                new ReleaseYear(1999),
                null,
                null,
                new Rating(new BigDecimal("8.2")),
                25000,
                null,
                null,
                136,
                MediaType.MOVIE,
                "/matrix.jpg",
                "en",
                "US",
                "R",
                "Neo awakens.",
                "https://www.imdb.com/title/tt0133093/",
                Set.of(Genre.SCI_FI),
                MetadataSource.TMDB,
                null,
                null,
                0,
                "/backdrop.jpg",
                "Free your mind",
                null,
                new BigDecimal("95.0"),
                null,
                null,
                null,
                NOW,
                NOW.plus(180L, ChronoUnit.DAYS)
        );

        MediaCatalogLookupPort lookupPort = new StubCatalogLookupPort() {
            @Override
            public LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
                tmdbFetchCount.incrementAndGet();
                if (tmdbId == 603L) {
                    return new LookupOutcome.Found(fetchedItem, CatalogEnrichment.empty());
                }
                return new LookupOutcome.NotFound();
            }
        };

        CatalogEnrichmentRepositoryPort enrichmentRepo = new CatalogEnrichmentRepositoryPort() {
            @Override
            public void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment) {
            }

            @Override
            public void saveOmdbAwards(MediaId mediaId, String awardsText) {
            }

            @Override
            public Optional<Franchise> findFranchise(long tmdbCollectionId) {
                return Optional.empty();
            }

            @Override
            public void saveFranchise(Franchise franchise) {
            }
        };

        CatalogEnrichmentReadPort readPort = (mediaId, region) -> mediaRepo.findById(mediaId)
                .map(item -> new MediaDetails(item, null, List.of(), List.of(), List.of(), null, List.of()));

        GetMediaDetailsUseCase getDetails = new GetMediaDetailsUseCase(
                readPort,
                userRepo,
                new StubReviewRepository(),
                RegionCode.of("ES")
        );

        ResolveTmdbMediaUseCase resolveUseCase = new ResolveTmdbMediaUseCase(
                mediaRepo,
                lookupPort,
                enrichmentRepo,
                getDetails,
                new NoopTransactionPort(),
                CLOCK
        );

        MediaDetailsView first = resolveUseCase.execute(userId, 603L, MediaType.MOVIE, RegionCode.of("ES"));
        assertEquals("The Matrix", first.details().item().title());
        assertEquals(1, tmdbFetchCount.get());

        MediaDetailsView second = resolveUseCase.execute(userId, 603L, MediaType.MOVIE, RegionCode.of("ES"));
        assertEquals("The Matrix", second.details().item().title());
        assertEquals(1, tmdbFetchCount.get());

        assertThrows(
                ResourceNotFoundException.class,
                () -> resolveUseCase.execute(userId, 999999L, MediaType.MOVIE, RegionCode.of("ES"))
        );
    }

    @Test
    void watchlistBuilderUseCases_enforceOwnershipAndSyncMembership() {
        UserId owner = UserId.random();
        UserId stranger = UserId.random();
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        NoopTransactionPort tx = new NoopTransactionPort();

        MediaItem item = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0111161"),
                278L,
                "The Shawshank Redemption",
                null,
                "Frank Darabont",
                new ReleaseYear(1994),
                new Rating(new BigDecimal("9.3")),
                2900000,
                null,
                null,
                null,
                null,
                142,
                MediaType.MOVIE,
                null,
                "en",
                "US",
                "R",
                "Two imprisoned men bond.",
                "https://www.imdb.com/title/tt0111161/",
                Set.of(Genre.DRAMA),
                MetadataSource.CSV,
                null,
                null,
                0,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        mediaRepo.insertMissing(List.of(item));

        CreateEmptyWatchlistUseCase createEmpty = new CreateEmptyWatchlistUseCase(watchlistRepo, tx, CLOCK);
        WatchlistSummary listA = createEmpty.execute(owner, "Queue A");
        WatchlistSummary listB = createEmpty.execute(owner, "Queue B");
        assertNotNull(listA.id());
        assertEquals(0, listA.itemCount());
        assertThrows(DuplicateResourceException.class, () -> createEmpty.execute(owner, "Queue A"));

        Watchlist officialList = Watchlist.createOfficial(owner, "Official", List.of(), NOW);
        watchlistRepo.save(officialList);

        AddWatchlistItemUseCase addItem = new AddWatchlistItemUseCase(watchlistRepo, mediaRepo, tx, CLOCK);
        RemoveWatchlistItemUseCase removeItem = new RemoveWatchlistItemUseCase(watchlistRepo, tx, CLOCK);
        SyncMediaWatchlistMembershipUseCase syncMembership = new SyncMediaWatchlistMembershipUseCase(
                watchlistRepo, mediaRepo, tx, CLOCK);

        assertTrue(addItem.execute(owner, listA.id(), item.id()));
        assertFalse(addItem.execute(owner, listA.id(), item.id()));
        assertThrows(ForbiddenException.class, () -> addItem.execute(stranger, listA.id(), item.id()));
        assertThrows(ForbiddenException.class, () -> addItem.execute(owner, officialList.id(), item.id()));

        List<WatchlistId> synced = syncMembership.execute(owner, item.id(), Set.of(listB.id()));
        assertEquals(List.of(listB.id()), synced);
        assertFalse(watchlistRepo.findById(listA.id()).orElseThrow().mediaItemIds().contains(item.id()));
        assertTrue(watchlistRepo.findById(listB.id()).orElseThrow().mediaItemIds().contains(item.id()));

        assertThrows(
                ForbiddenException.class,
                () -> syncMembership.execute(stranger, item.id(), Set.of(listB.id()))
        );

        assertTrue(removeItem.execute(owner, listB.id(), item.id()));
        assertFalse(removeItem.execute(owner, listB.id(), item.id()));
    }

    private abstract static class StubCatalogLookupPort implements MediaCatalogLookupPort {
        @Override
        public LookupOutcome lookupByImdbId(ImdbId imdbId) {
            return new LookupOutcome.NotFound();
        }

        @Override
        public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
            return List.of();
        }

        @Override
        public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
            return Optional.empty();
        }
    }

    private static final class StubReviewRepository implements com.imdbselector.application.port.out.ReviewRepository {
        @Override
        public com.imdbselector.domain.model.Review saveReview(com.imdbselector.domain.model.Review review) {
            return review;
        }

        @Override
        public Optional<com.imdbselector.domain.model.Review> findReviewByIdAndUser(
                com.imdbselector.domain.valueobject.ReviewId reviewId,
                UserId userId
        ) {
            return Optional.empty();
        }

        @Override
        public List<com.imdbselector.domain.model.Review> findReviewsByUserAndMedia(UserId userId, MediaId mediaId) {
            return List.of();
        }

        @Override
        public List<com.imdbselector.domain.model.Review> findReviewsByUser(UserId userId, int limit, int offset) {
            return List.of();
        }

        @Override
        public void updateReview(com.imdbselector.domain.model.Review review) {
        }

        @Override
        public void deleteReview(com.imdbselector.domain.valueobject.ReviewId reviewId, UserId userId) {
        }

        @Override
        public Optional<com.imdbselector.domain.model.Review> findLatestRatedReview(UserId userId, MediaId mediaId) {
            return Optional.empty();
        }

        @Override
        public Optional<com.imdbselector.domain.model.UserMediaRating> findUserRating(UserId userId, MediaId mediaId) {
            return Optional.empty();
        }

        @Override
        public Map<MediaId, Rating> findUserRatingsByUser(UserId userId) {
            return Map.of();
        }

        @Override
        public Map<MediaId, java.time.LocalDate> findLastWatchedDatesByUser(UserId userId) {
            return Map.of();
        }

        @Override
        public List<com.imdbselector.domain.model.UserMediaRating> findAllUserRatings(UserId userId) {
            return List.of();
        }

        @Override
        public void upsertUserRatingAndAdjustAggregate(
                UserId userId,
                MediaId mediaId,
                Rating rating,
                Instant updatedAt
        ) {
        }

        @Override
        public boolean deleteUserRatingAndAdjustAggregate(UserId userId, MediaId mediaId) {
            return false;
        }

        @Override
        public void deleteAllByUserAndAdjustAggregates(UserId userId) {
        }
    }
}
