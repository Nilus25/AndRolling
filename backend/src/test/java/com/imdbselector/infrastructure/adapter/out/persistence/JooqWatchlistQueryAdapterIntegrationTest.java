package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.LiveWatchlistResolver;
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
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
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
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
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

        MediaItem item1 = MediaItem.builder(MediaId.random(), "Blade Runner", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0000101"))
                .tmdbId(101L)
                .originalTitle("Blade Runner")
                .director("Ridley Scott")
                .releaseYear(new ReleaseYear(1982))
                .imdbRating(new Rating(new BigDecimal("8.1")))
                .imdbVotes(800000)
                .tmdbRating(new Rating(new BigDecimal("7.9")))
                .tmdbVotes(13000)
                .rtCriticScore(89)
                .metacriticScore(84)
                .runtimeMinutes(117)
                .posterPath("/p1.jpg")
                .originalLanguage("en")
                .originCountry("US, HK")
                .rated("R")
                .overview("Replicant hunter.")
                .imdbUrl("https://www.imdb.com/title/tt0000101/")
                .genres(Set.of(Genre.SCI_FI, Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        MediaItem item2 = MediaItem.builder(MediaId.random(), "Blade Runner 2049", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0000102"))
                .tmdbId(102L)
                .director("Denis Villeneuve")
                .releaseYear(new ReleaseYear(2017))
                .imdbRating(new Rating(new BigDecimal("8.0")))
                .imdbVotes(680000)
                .tmdbRating(new Rating(new BigDecimal("7.6")))
                .tmdbVotes(13500)
                .rtCriticScore(88)
                .metacriticScore(81)
                .runtimeMinutes(164)
                .posterPath("/p2.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("R")
                .overview("Young blade runner.")
                .imdbUrl("https://www.imdb.com/title/tt0000102/")
                .genres(Set.of(Genre.SCI_FI, Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        MediaItem item3 = MediaItem.builder(MediaId.random(), "Severance", MediaType.TV_SERIES)
                .imdbId(new ImdbId("tt0000103"))
                .tmdbId(103L)
                .director("Ben Stiller")
                .releaseYear(new ReleaseYear(2022))
                .imdbRating(new Rating(new BigDecimal("8.7")))
                .imdbVotes(350000)
                .tmdbRating(new Rating(new BigDecimal("8.4")))
                .tmdbVotes(1900)
                .rtCriticScore(97)
                .metacriticScore(83)
                .runtimeMinutes(50)
                .posterPath("/p3.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("TV-MA")
                .overview("Work-life balance.")
                .imdbUrl("https://www.imdb.com/title/tt0000103/")
                .genres(Set.of(Genre.DRAMA, Genre.MYSTERY))
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        MediaItem item4 = MediaItem.builder(MediaId.random(), "100% Parasite", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0000104"))
                .tmdbId(104L)
                .originalTitle("Gisaengchung")
                .director("Bong Joon Ho")
                .releaseYear(new ReleaseYear(2019))
                .imdbRating(new Rating(new BigDecimal("8.5")))
                .imdbVotes(950000)
                .tmdbRating(new Rating(new BigDecimal("8.5")))
                .tmdbVotes(18000)
                .rtCriticScore(99)
                .metacriticScore(96)
                .runtimeMinutes(132)
                .posterPath("/p4.jpg")
                .originalLanguage("ko")
                .originCountry("KR")
                .overview("Greed and class discrimination.")
                .imdbUrl("https://www.imdb.com/title/tt0000104/")
                .genres(Set.of(Genre.THRILLER, Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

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
                FIXED_NOW,
                false,
                null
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
                null,
                null,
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
                null,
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
                FIXED_NOW,
                false,
                null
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

        FilterCriteria subQueryCriteria = FilterCriteria.builder()
                .query("sub:true")
                .build();
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), subQueryCriteria, SortBy.DEFAULT, SortDirection.DESC);
        PagedWatchlistItems subQueryPage = sqlUseCase.executePaged(
                userId, watchlist.id(), subQueryCriteria, SortBy.DEFAULT, SortDirection.DESC, 0, 10);
        assertThat(subQueryPage.items()).singleElement().satisfies(view -> {
            assertThat(view.item().id()).isEqualTo(item2.id());
            assertThat(view.matchedOffers()).isNotEmpty();
        });

        Watchlist sequelOnlyList = watchlistRepo.save(new Watchlist(
                WatchlistId.random(),
                userId,
                "Sequel Only List",
                WatchlistVisibility.PRIVATE,
                null,
                List.of(item2.id()),
                FIXED_NOW,
                FIXED_NOW,
                false,
                null
        ));
        FilterCriteria excludeSequelsCriteria = FilterCriteria.builder()
                .excludeSequels(true)
                .build();
        assertParity(inMemoryUseCase, sqlUseCase, userId, sequelOnlyList.id(), excludeSequelsCriteria, SortBy.DEFAULT, SortDirection.DESC);
        assertThat(sqlUseCase.executePaged(userId, sequelOnlyList.id(), excludeSequelsCriteria, SortBy.DEFAULT, SortDirection.DESC, 0, 10)
                .items()).singleElement().satisfies(view -> assertThat(view.item().id()).isEqualTo(item2.id()));

        userRepo.addSeenMedia(userId, item4.id(), FIXED_NOW.plusSeconds(60));
        PagedWatchlistItems expectedVirtual = inMemoryUseCase.executePaged(
                userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN), FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC, 0, 100);
        PagedWatchlistItems actualVirtual = sqlUseCase.executePaged(
                userId, new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN), FilterCriteria.unfiltered(), SortBy.DEFAULT, SortDirection.DESC, 0, 100);
        assertThat(actualVirtual.items().stream().map(v -> v.item().id()).toList())
                .containsExactlyElementsOf(expectedVirtual.items().stream().map(v -> v.item().id()).toList());

        JooqCommunityTagRepository communityTagRepo = new JooqCommunityTagRepository(dsl);
        TagSlug slowBurnSlug = TagSlug.of("slow-burn-parity");
        communityTagRepo.attachAndUpvote(userId, item1.id(), slowBurnSlug, "Slow Burn Parity", FIXED_NOW);
        FilterCriteria slugTagQuery = FilterCriteria.builder().query("tag:slow-burn-parity").build();
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), slugTagQuery, SortBy.DEFAULT, SortDirection.DESC);
        assertThat(sqlUseCase.executePaged(userId, watchlist.id(), slugTagQuery, SortBy.DEFAULT, SortDirection.DESC, 0, 10).items())
                .singleElement().satisfies(v -> assertThat(v.item().id()).isEqualTo(item1.id()));

        communityTagRepo.castOrClearVote(userId, item1.id(), TagSlug.of("cyberpunk"), (short) -1, FIXED_NOW);
        FilterCriteria hiddenTagQuery = FilterCriteria.builder().query("tag:cyberpunk").build();
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), hiddenTagQuery, SortBy.DEFAULT, SortDirection.DESC);
        assertThat(sqlUseCase.executePaged(userId, watchlist.id(), hiddenTagQuery, SortBy.DEFAULT, SortDirection.DESC, 0, 10).items())
                .isEmpty();

        communityTagRepo.setTagBlocked(slowBurnSlug, true);
        assertParity(inMemoryUseCase, sqlUseCase, userId, watchlist.id(), slugTagQuery, SortBy.DEFAULT, SortDirection.DESC);
        assertThat(sqlUseCase.executePaged(userId, watchlist.id(), slugTagQuery, SortBy.DEFAULT, SortDirection.DESC, 0, 10).items())
                .isEmpty();

        JooqFriendshipRepository friendRepo = new JooqFriendshipRepository(dsl);
        JooqWatchlistDirectShareRepository shareRepo = new JooqWatchlistDirectShareRepository(dsl);
        LiveWatchlistResolver liveResolver = new LiveWatchlistResolver(
                watchlistRepo, friendRepo, shareRepo, virtualRead, userRepo, queryAdapter);
        AccessibleWatchlistReferenceResolver refResolver = new AccessibleWatchlistReferenceResolver(
                watchlistRepo, watchlistRepo, subscriptionRepo, friendRepo, shareRepo, liveResolver);
        GetWatchlistItemsUseCase f42InMemory = new GetWatchlistItemsUseCase(
                watchlistRepo, subscriptionRepo, friendRepo, shareRepo, mediaRepo, userRepo, reviewRepo,
                virtualRead, filterLookup, null, null, liveResolver, refResolver,
                RegionCode.of("ES"), ScoreSourcePreference.OMDB);
        GetWatchlistItemsUseCase f42Sql = new GetWatchlistItemsUseCase(
                watchlistRepo, subscriptionRepo, friendRepo, shareRepo, mediaRepo, userRepo, reviewRepo,
                virtualRead, filterLookup, queryAdapter, null, liveResolver, refResolver,
                RegionCode.of("ES"), ScoreSourcePreference.OMDB);

        Watchlist sourceListA = Watchlist.create(userId, "Sci-Fi Vault", List.of(item1.id(), item2.id()), FIXED_NOW);
        Watchlist sourceListB = Watchlist.create(userId, "Recent Picks", List.of(item2.id(), item3.id()), FIXED_NOW);
        Watchlist excludeTarget = Watchlist.create(userId, "Skip Vault", List.of(item2.id()), FIXED_NOW);
        watchlistRepo.save(sourceListA);
        watchlistRepo.save(sourceListB);
        watchlistRepo.save(excludeTarget);

        FilterCriteria queryListCriteria = FilterCriteria.builder()
                .query("list:\"Sci-Fi Vault\" AND -list:\"Skip Vault\"")
                .build();
        assertParity(f42InMemory, f42Sql, userId, watchlist.id(), queryListCriteria, SortBy.RATING, SortDirection.DESC);
        assertThat(f42Sql.executePaged(userId, watchlist.id(), queryListCriteria, SortBy.RATING, SortDirection.DESC, 0, 10).items())
                .singleElement().satisfies(v -> assertThat(v.item().id()).isEqualTo(item1.id()));

        FilterCriteria virtualListQuery = FilterCriteria.builder()
                .query("list:watched")
                .build();
        assertParity(f42InMemory, f42Sql, userId, watchlist.id(), virtualListQuery, SortBy.DEFAULT, SortDirection.DESC);
        assertThat(f42Sql.executePaged(userId, watchlist.id(), virtualListQuery, SortBy.DEFAULT, SortDirection.DESC, 0, 10).items())
                .extracting(v -> v.item().id())
                .contains(item4.id());

        FilterCriteria facetCrossList = FilterCriteria.builder()
                .includeLists(Set.of(sourceListA.id().value().toString(), sourceListB.id().value().toString()))
                .excludeLists(Set.of(excludeTarget.id().value().toString()))
                .build();
        assertParity(f42InMemory, f42Sql, userId, watchlist.id(), facetCrossList, SortBy.TITLE, SortDirection.ASC);
        assertThat(f42Sql.executePaged(userId, watchlist.id(), facetCrossList, SortBy.TITLE, SortDirection.ASC, 0, 10).items())
                .extracting(v -> v.item().id())
                .containsExactly(item1.id(), item3.id());

        Watchlist liveUnion = Watchlist.createLiveLinked(
                userId, "Live Union Parity",
                new LiveWatchlistDefinition(LiveWatchlistOperator.UNION, List.of(
                        new LiveWatchlistSource.Persisted(sourceListA.id()),
                        new LiveWatchlistSource.Persisted(sourceListB.id()))),
                WatchlistVisibility.PRIVATE, FIXED_NOW);
        Watchlist liveIntersect = Watchlist.createLiveLinked(
                userId, "Live Intersect Parity",
                new LiveWatchlistDefinition(LiveWatchlistOperator.INTERSECTION, List.of(
                        new LiveWatchlistSource.Persisted(sourceListA.id()),
                        new LiveWatchlistSource.Persisted(sourceListB.id()))),
                WatchlistVisibility.PRIVATE, FIXED_NOW);
        Watchlist liveDiff = Watchlist.createLiveLinked(
                userId, "Live Diff Parity",
                new LiveWatchlistDefinition(LiveWatchlistOperator.DIFFERENCE, List.of(
                        new LiveWatchlistSource.Persisted(sourceListA.id()),
                        new LiveWatchlistSource.Persisted(sourceListB.id()))),
                WatchlistVisibility.PRIVATE, FIXED_NOW);
        watchlistRepo.save(liveUnion);
        watchlistRepo.save(liveIntersect);
        watchlistRepo.save(liveDiff);

        assertParity(f42InMemory, f42Sql, userId, liveUnion.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC);
        assertParity(f42InMemory, f42Sql, userId, liveIntersect.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC);
        assertParity(f42InMemory, f42Sql, userId, liveDiff.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC);
        assertThat(f42Sql.executePaged(userId, liveUnion.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC, 0, 10).items())
                .extracting(v -> v.item().id())
                .containsExactly(item1.id(), item2.id(), item3.id());
        assertThat(f42Sql.executePaged(userId, liveIntersect.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC, 0, 10).items())
                .extracting(v -> v.item().id())
                .containsExactly(item2.id());
        assertThat(f42Sql.executePaged(userId, liveDiff.id(), FilterCriteria.unfiltered(), SortBy.TITLE, SortDirection.ASC, 0, 10).items())
                .extracting(v -> v.item().id())
                .containsExactly(item1.id());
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
