package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CrewJob;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.OfferType;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;
import static org.assertj.core.api.Assertions.assertThat;

class JooqWatchlistQueryAdapterIntegrationTest extends PostgresTestBase {
    private static final Instant FIXED_NOW = Instant.parse("2026-12-05T12:00:00Z");

    @Test
    void sqlPushDownMatchesInMemoryDomainFilteringSortingAndStats() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, clock);
        JooqUserRepository userRepo = new JooqUserRepository(dsl);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);
        JooqWatchlistSubscriptionRepository subscriptionRepo = new JooqWatchlistSubscriptionRepository(dsl);
        JooqReviewRepository reviewRepo = new JooqReviewRepository(dsl);
        JooqCatalogEnrichmentRepository enrichmentRepo = new JooqCatalogEnrichmentRepository(dsl, clock);
        JooqMediaFilterLookupAdapter filterLookup = new JooqMediaFilterLookupAdapter(dsl);
        JooqVirtualWatchlistReadAdapter virtualRead = new JooqVirtualWatchlistReadAdapter(dsl);
        JooqWatchlistQueryAdapter queryAdapter = new JooqWatchlistQueryAdapter(dsl, filterLookup);

        User user = User.register(
                "parity_user_" + UUID.randomUUID().toString().substring(0, 8),
                "hash_placeholder",
                FIXED_NOW
        );
        user.changeQueryFlavor(QueryFlavor.NETFLIX_AND_CHILL);
        user.changeWatchRegion(RegionCode.of("ES"));
        user.replaceSubscriptions(Set.of(new UserSubscription(8, RegionCode.of("ES"))));
        UserId userId = user.id();
        userRepo.save(user);

        MediaItem item1 = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0000101"),
                101L,
                "Blade Runner",
                "Blade Runner",
                "Ridley Scott",
                new ReleaseYear(1982),
                new Rating(new BigDecimal("8.1")),
                800000,
                new Rating(new BigDecimal("7.9")),
                13000,
                89,
                84,
                117,
                MediaType.MOVIE,
                "/p1.jpg",
                "en",
                "US, HK",
                "R",
                "Replicant hunter.",
                "https://www.imdb.com/title/tt0000101/",
                Set.of(Genre.SCI_FI, Genre.DRAMA),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        MediaItem item2 = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0000102"),
                102L,
                "Blade Runner 2049",
                null,
                "Denis Villeneuve",
                new ReleaseYear(2017),
                new Rating(new BigDecimal("8.0")),
                680000,
                new Rating(new BigDecimal("7.6")),
                13500,
                88,
                81,
                164,
                MediaType.MOVIE,
                "/p2.jpg",
                "en",
                "US",
                "R",
                "Young blade runner.",
                "https://www.imdb.com/title/tt0000102/",
                Set.of(Genre.SCI_FI, Genre.DRAMA),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        MediaItem item3 = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0000103"),
                103L,
                "Severance",
                null,
                "Ben Stiller",
                new ReleaseYear(2022),
                new Rating(new BigDecimal("8.7")),
                350000,
                new Rating(new BigDecimal("8.4")),
                1900,
                97,
                83,
                50,
                MediaType.TV_SERIES,
                "/p3.jpg",
                "en",
                "US",
                "TV-MA",
                "Work-life balance.",
                "https://www.imdb.com/title/tt0000103/",
                Set.of(Genre.DRAMA, Genre.MYSTERY),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        MediaItem item4 = new MediaItem(
                MediaId.random(),
                new ImdbId("tt0000104"),
                104L,
                "100% Parasite",
                "Gisaengchung",
                "Bong Joon Ho",
                new ReleaseYear(2019),
                new Rating(new BigDecimal("8.5")),
                950000,
                new Rating(new BigDecimal("8.5")),
                18000,
                99,
                96,
                132,
                MediaType.MOVIE,
                "/p4.jpg",
                "ko",
                "KR",
                null,
                "Greed and class discrimination.",
                "https://www.imdb.com/title/tt0000104/",
                Set.of(Genre.THRILLER, Genre.DRAMA),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        mediaRepo.upsertAuthoritative(List.of(item1, item2, item3, item4));

        Instant expiresAt = FIXED_NOW.plus(7, ChronoUnit.DAYS);
        enrichmentRepo.saveEnrichment(item1.id(), new CatalogEnrichment(
                "/b1.jpg",
                "Man has made his match.",
                null,
                BigDecimal.valueOf(55.0),
                new SeriesRun(null, null, null),
                "Won 2 BAFTAs.",
                new Franchise(422837L, "Blade Runner Collection", "/br.jpg", 2, FIXED_NOW, expiresAt),
                new FranchisePlacement(422837L, 1),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(Tag.systemSeed(90001L, TagSlug.of("cyberpunk"), "Cyberpunk")),
                FIXED_NOW,
                expiresAt
        ));

        enrichmentRepo.saveEnrichment(item2.id(), new CatalogEnrichment(
                "/b2.jpg",
                "More human than human.",
                null,
                BigDecimal.valueOf(95.0),
                new SeriesRun(null, null, null),
                "Won 2 Oscars.",
                new Franchise(422837L, "Blade Runner Collection", "/br.jpg", 2, FIXED_NOW, expiresAt),
                new FranchisePlacement(422837L, 2),
                List.of(new CastMember(Person.discovered(30614L, "Ryan Gosling", "/rg.jpg"), (short) 0)),
                List.of(new CrewMember(Person.discovered(137427L, "Denis Villeneuve", null), CrewJob.DIRECTOR)),
                List.of(Studio.discovered(12L, StudioKind.PRODUCTION, "Alcon Entertainment", null)),
                List.of(new RegionalAvailability(
                        RegionCode.of("ES"),
                        "https://www.justwatch.com/es/pelicula/blade-runner-2049",
                        List.of(new StreamingOffer(
                                new StreamingService(8, "Netflix", "/nf.png"),
                                OfferType.SUBSCRIPTION
                        )),
                        FIXED_NOW,
                        expiresAt
                )),
                List.of(),
                FIXED_NOW,
                expiresAt
        ));

        enrichmentRepo.saveEnrichment(item3.id(), new CatalogEnrichment(
                "/b3.jpg",
                null,
                null,
                BigDecimal.valueOf(120.0),
                new SeriesRun(2, 19, "Returning Series"),
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                FIXED_NOW,
                expiresAt
        ));

        dsl.update(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.APP_RATING_SUM, new BigDecimal("18.00"))
                .set(MEDIA_ITEMS.APP_RATING_COUNT, 2)
                .where(MEDIA_ITEMS.ID.eq(item2.id().value()))
                .execute();

        user.markAsSeen(item1.id());
        user.startProgress(item3);
        userRepo.save(user);

        reviewRepo.saveReview(Review.create(
                userId,
                item1.id(),
                new Rating(new BigDecimal("9.5")),
                new ReviewText("Classic."),
                LocalDate.of(2026, 11, 20),
                FIXED_NOW
        ));
        reviewRepo.upsertUserRatingAndAdjustAggregate(
                userId, item1.id(), new Rating(new BigDecimal("9.5")), FIXED_NOW);
        reviewRepo.saveReview(Review.create(
                userId,
                item4.id(),
                new Rating(new BigDecimal("9.0")),
                new ReviewText("Masterpiece."),
                LocalDate.of(2026, 12, 1),
                FIXED_NOW
        ));
        reviewRepo.upsertUserRatingAndAdjustAggregate(
                userId, item4.id(), new Rating(new BigDecimal("9.0")), FIXED_NOW);

        Watchlist watchlist = new Watchlist(
                WatchlistId.random(),
                userId,
                "Parity List",
                WatchlistVisibility.PRIVATE,
                null,
                List.of(item1.id(), item2.id(), item3.id(), item4.id()),
                FIXED_NOW,
                FIXED_NOW
        );
        watchlistRepo.save(watchlist);

        dsl.update(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.ADDED_AT, FIXED_NOW.minus(4, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlist.id().value()))
                .and(WATCHLIST_ITEMS.MEDIA_ID.eq(item1.id().value()))
                .execute();
        dsl.update(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.ADDED_AT, FIXED_NOW.minus(2, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlist.id().value()))
                .and(WATCHLIST_ITEMS.MEDIA_ID.eq(item2.id().value()))
                .execute();
        dsl.update(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.ADDED_AT, FIXED_NOW.minus(1, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlist.id().value()))
                .and(WATCHLIST_ITEMS.MEDIA_ID.eq(item3.id().value()))
                .execute();
        dsl.update(WATCHLIST_ITEMS)
                .set(WATCHLIST_ITEMS.ADDED_AT, FIXED_NOW.minus(3, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(watchlist.id().value()))
                .and(WATCHLIST_ITEMS.MEDIA_ID.eq(item4.id().value()))
                .execute();

        GetWatchlistItemsUseCase inMemoryUseCase = new GetWatchlistItemsUseCase(
                watchlistRepo,
                subscriptionRepo,
                mediaRepo,
                userRepo,
                reviewRepo,
                virtualRead,
                filterLookup,
                RegionCode.of("ES"),
                ScoreSourcePreference.OMDB
        );
        GetWatchlistItemsUseCase sqlUseCase = new GetWatchlistItemsUseCase(
                watchlistRepo,
                subscriptionRepo,
                mediaRepo,
                userRepo,
                reviewRepo,
                virtualRead,
                filterLookup,
                queryAdapter,
                RegionCode.of("ES"),
                ScoreSourcePreference.OMDB
        );

        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.ADDED_AT, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.ADDED_AT, SortDirection.ASC);
        assertThat(sqlUseCase.executePaged(userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.ADDED_AT, SortDirection.DESC, 0, 10)
                .items()
                .stream()
                .map(v -> v.item().id())
                .toList())
                .containsExactly(item3.id(), item2.id(), item4.id(), item1.id());
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false, null, "100%", null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), false, false, null, Set.of()),
                SortBy.TITLE, SortDirection.ASC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false, null, "Cyberpunk", null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), true, false, null, Set.of()),
                SortBy.YEAR, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false, null, null, null,
                        Set.of("US"), Set.of("Unrated", "R", "TV-MA"), Set.of("en"), 1, 3, Set.of("Returning Series"), false, false, null, Set.of()),
                SortBy.RUNTIME, SortDirection.ASC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false, null, null, null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), false, true, RegionCode.of("ES"), Set.of()),
                SortBy.APP_RATING, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), true, false,
                        "(genre:sci-fi OR genre:thriller) AND NOT seen AND rating >= 8.0",
                        null, null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), false, false, null, Set.of()),
                SortBy.MY_RATING, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false,
                        "actor:gosling AND studio:alcon AND sequel",
                        null, null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), false, false, null, Set.of()),
                SortBy.WATCHED_AT, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.UNSEEN, SortDirection.DESC);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.STARTED, SortDirection.DESC);

        PagedWatchlistItems pageZero = sqlUseCase.executePaged(
                userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC, 0, 2);
        PagedWatchlistItems pageOne = sqlUseCase.executePaged(
                userId, watchlist.id(), FilterCriteria.unfiltered(), SortBy.RATING, SortDirection.DESC, 1, 2);
        assertThat(pageZero.items()).hasSize(2);
        assertThat(pageZero.hasMore()).isTrue();
        assertThat(pageOne.items()).hasSize(2);
        assertThat(pageOne.hasMore()).isFalse();
        assertThat(pageZero.totalItems()).isEqualTo(4);

        PagedWatchlistItems emptySearch = sqlUseCase.executePaged(
                userId,
                watchlist.id(),
                new FilterCriteria(null, null, null, null, null, null, null, null,
                        Set.of(), Set.of(), List.of(), false, false, null, "zzzz_nonexistent", null,
                        Set.of(), Set.of(), Set.of(), null, null, Set.of(), false, false, null, Set.of()),
                SortBy.DEFAULT,
                SortDirection.DESC,
                0,
                100
        );
        assertThat(emptySearch.items()).isEmpty();
        assertThat(emptySearch.totalItems()).isZero();
        assertThat(emptySearch.unseenCount()).isZero();
        assertThat(emptySearch.avgRating()).isNull();
        assertThat(emptySearch.topGenre()).isNull();

        Watchlist publicWatchlist = new Watchlist(
                WatchlistId.random(),
                userId,
                "Public Parity List",
                WatchlistVisibility.PUBLIC,
                null,
                List.of(item1.id(), item2.id()),
                FIXED_NOW,
                FIXED_NOW
        );
        watchlistRepo.save(publicWatchlist);
        PagedWatchlistItems guestPage = sqlUseCase.executePaged(
                null, publicWatchlist.id(), FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC, 0, 100);
        assertThat(guestPage.items()).hasSize(1);

        FilterCriteria sliceCriteria = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false,
                "(genre:sci-fi OR genre:thriller) AND NOT seen",
                null, null,
                Set.of(), Set.of(), Set.of(), null, null, Set.of(), true, false, RegionCode.of("ES"), Set.of()
        );
        List<MediaId> expectedSliceIds = inMemoryUseCase.executePaged(
                        userId, watchlist.id(), sliceCriteria, SortBy.DEFAULT, SortDirection.DESC, 0, 100)
                .items().stream().map(v -> v.item().id()).toList();
        List<MediaId> actualSliceIds = queryAdapter.queryMatchingMediaIds(
                new WatchlistTarget.Persisted(watchlist.id()),
                userId,
                sliceCriteria,
                RegionCode.of("ES"),
                user.subscriptions(),
                ScoreSourcePreference.OMDB,
                100
        );
        assertThat(actualSliceIds).containsExactlyElementsOf(expectedSliceIds);

        List<MediaId> added = watchlistRepo.addItems(
                publicWatchlist.id(), List.of(item1.id(), item3.id(), item4.id()), FIXED_NOW);
        assertThat(added).containsExactlyInAnyOrder(item3.id(), item4.id());
        List<MediaId> removed = watchlistRepo.removeItems(
                publicWatchlist.id(), List.of(item3.id(), item4.id()), FIXED_NOW);
        assertThat(removed).containsExactlyInAnyOrder(item3.id(), item4.id());
        assertThat(watchlistRepo.findById(publicWatchlist.id()).orElseThrow().mediaItemIds())
                .containsExactlyInAnyOrder(item1.id(), item2.id());
    }

    private static void assertParity(
            GetWatchlistItemsUseCase inMemoryUseCase,
            GetWatchlistItemsUseCase sqlUseCase,
            UserId userId,
            WatchlistId watchlistId,
            FilterCriteria criteria,
            SortBy sortBy,
            SortDirection sortDirection
    ) {
        PagedWatchlistItems expected = inMemoryUseCase.executePaged(userId, watchlistId, criteria, sortBy, sortDirection, 0, 100);
        PagedWatchlistItems actual = sqlUseCase.executePaged(userId, watchlistId, criteria, sortBy, sortDirection, 0, 100);

        List<MediaId> expectedIds = expected.items().stream().map(v -> v.item().id()).toList();
        List<MediaId> actualIds = actual.items().stream().map(v -> v.item().id()).toList();
        assertThat(actualIds).containsExactlyElementsOf(expectedIds);
        assertThat(actual.totalItems()).isEqualTo(expected.totalItems());
        assertThat(actual.unseenCount()).isEqualTo(expected.unseenCount());
        assertThat(actual.avgRating()).isEqualTo(expected.avgRating());
        assertThat(actual.topGenre()).isEqualTo(expected.topGenre());

        for (int i = 0; i < expected.items().size(); i++) {
            WatchlistItemView expView = expected.items().get(i);
            WatchlistItemView actView = actual.items().get(i);
            assertThat(actView.seen()).isEqualTo(expView.seen());
            assertThat(actView.inProgress()).isEqualTo(expView.inProgress());
            assertThat(actView.userRating()).isEqualTo(expView.userRating());
            assertThat(actView.lastWatchedAt()).isEqualTo(expView.lastWatchedAt());
            assertThat(actView.matchedOffers()).isEqualTo(expView.matchedOffers());
        }
    }
}
