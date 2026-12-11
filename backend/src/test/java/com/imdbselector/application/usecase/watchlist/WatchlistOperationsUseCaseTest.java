package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryReviewRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistOperationsUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryWatchlistRepository watchlistRepo;
    private InMemoryWatchlistSubscriptionRepository subRepo;
    private InMemoryVirtualWatchlistReadPort virtualPort;
    private InMemoryMediaItemRepository mediaRepo;
    private InMemoryUserRepository userRepo;
    private InMemoryReviewRepository reviewRepo;

    private PreviewWatchlistOperationUseCase previewUseCase;
    private ExecuteWatchlistOperationUseCase executeUseCase;
    private BatchAddWatchlistItemsUseCase batchAddUseCase;
    private BatchRemoveWatchlistItemsUseCase batchRemoveUseCase;

    private User alice;
    private User bob;
    private MediaItem matrix;
    private MediaItem bladeRunner;
    private MediaItem severance;
    private MediaItem parasite;

    @BeforeEach
    void setUp() {
        watchlistRepo = new InMemoryWatchlistRepository();
        subRepo = new InMemoryWatchlistSubscriptionRepository();
        virtualPort = new InMemoryVirtualWatchlistReadPort();
        mediaRepo = new InMemoryMediaItemRepository();
        userRepo = new InMemoryUserRepository();
        reviewRepo = new InMemoryReviewRepository();

        NoopTransactionPort tx = new NoopTransactionPort();
        RegionCode defaultRegion = RegionCode.of("ES");

        previewUseCase = new PreviewWatchlistOperationUseCase(
                watchlistRepo, subRepo, virtualPort, null, mediaRepo, userRepo, reviewRepo, null,
                defaultRegion, ScoreSourcePreference.OMDB);
        executeUseCase = new ExecuteWatchlistOperationUseCase(
                watchlistRepo, subRepo, virtualPort, null, mediaRepo, userRepo, reviewRepo, null,
                tx, FIXED_CLOCK, defaultRegion, ScoreSourcePreference.OMDB);
        batchAddUseCase = new BatchAddWatchlistItemsUseCase(watchlistRepo, mediaRepo, tx, FIXED_CLOCK);
        batchRemoveUseCase = new BatchRemoveWatchlistItemsUseCase(watchlistRepo, tx, FIXED_CLOCK);

        alice = User.register("alice", "hash", T0);
        bob = User.register("bob", "hash", T0);
        userRepo.save(alice);
        userRepo.save(bob);

        matrix = media("tt0133093", "The Matrix", 1999, "8.7", MediaType.MOVIE, Set.of(Genre.SCI_FI, Genre.ACTION));
        bladeRunner = media("tt0083658", "Blade Runner", 1982, "8.1", MediaType.MOVIE, Set.of(Genre.SCI_FI, Genre.DRAMA));
        severance = media("tt1128074", "Severance", 2022, "8.7", MediaType.TV_SERIES, Set.of(Genre.DRAMA, Genre.MYSTERY));
        parasite = media("tt6751668", "Parasite", 2019, "8.5", MediaType.MOVIE, Set.of(Genre.THRILLER, Genre.DRAMA));
        mediaRepo.upsertAuthoritative(List.of(matrix, bladeRunner, severance, parasite));
    }

    @Test
    void copyFromOfficialAndVirtualSourcesExcludesCheckedAndReturnsExactAddedIds() {
        Watchlist officialList = Watchlist.createOfficial(
                bob.id(), "Official Sci-Fi", List.of(matrix.id(), bladeRunner.id(), parasite.id()), T0);
        watchlistRepo.save(officialList);

        Watchlist targetList = Watchlist.create(alice.id(), "Alice Queue", List.of(matrix.id()), T0);
        watchlistRepo.save(targetList);

        WatchlistOperationPreview preview = previewUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(officialList.id())),
                        new OperationDestination.ExistingWatchlist(targetList.id()),
                        Set.of()
                )
        );
        assertThat(preview.newItemCount()).isEqualTo(2);
        assertThat(preview.duplicateCount()).isEqualTo(1);
        assertThat(preview.newItems()).extracting(MediaItem::id).containsExactly(bladeRunner.id(), parasite.id());
        assertThat(preview.duplicateItems()).extracting(MediaItem::id).containsExactly(matrix.id());

        WatchlistOperationResult applied = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(officialList.id())),
                        new OperationDestination.ExistingWatchlist(targetList.id()),
                        Set.of(parasite.id())
                )
        );
        assertThat(applied.createdNewWatchlist()).isFalse();
        assertThat(applied.addedMediaIds()).containsExactly(bladeRunner.id());
        assertThat(applied.excludedCount()).isEqualTo(1);
        assertThat(applied.watchlist().itemCount()).isEqualTo(2);

        BatchWatchlistItemsResult undone = batchRemoveUseCase.execute(
                alice.id(), targetList.id(), applied.addedMediaIds());
        assertThat(undone.affectedMediaIds()).containsExactly(bladeRunner.id());
        assertThat(undone.totalItems()).isEqualTo(1);
        assertThat(watchlistRepo.findById(targetList.id()).orElseThrow().mediaItemIds())
                .containsExactly(matrix.id());

        BatchWatchlistItemsResult redone = batchAddUseCase.execute(
                alice.id(), targetList.id(), applied.addedMediaIds());
        assertThat(redone.affectedMediaIds()).containsExactly(bladeRunner.id());
        assertThat(redone.totalItems()).isEqualTo(2);

        virtualPort.put(alice.id(), VirtualWatchlistKind.SEEN, List.of(matrix.id(), severance.id()));
        WatchlistOperationResult fromVirtual = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Virtual(VirtualWatchlistKind.SEEN)),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Watched Backup")),
                        Set.of()
                )
        );
        assertThat(fromVirtual.createdNewWatchlist()).isTrue();
        assertThat(fromVirtual.addedMediaIds()).containsExactly(matrix.id(), severance.id());
        assertThat(fromVirtual.watchlist().visibility()).isEqualTo(WatchlistVisibility.PRIVATE);
    }

    @Test
    void setOperationsAndFilterSliceCreateDerivedWatchlists() {
        Watchlist a = Watchlist.create(alice.id(), "List A", List.of(matrix.id(), bladeRunner.id(), severance.id()), T0);
        Watchlist b = Watchlist.create(bob.id(), "Bob Public", List.of(bladeRunner.id(), parasite.id()), T0);
        b.changeVisibility(WatchlistVisibility.PUBLIC, null, T0);
        watchlistRepo.save(a);
        watchlistRepo.save(b);

        WatchlistOperationResult union = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.BinarySetOp(
                                WatchlistOperationMode.UNION,
                                new WatchlistTarget.Persisted(a.id()),
                                new WatchlistTarget.Persisted(b.id())
                        ),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Union List")),
                        Set.of()
                )
        );
        assertThat(union.addedMediaIds())
                .containsExactly(matrix.id(), bladeRunner.id(), severance.id(), parasite.id());

        WatchlistOperationResult inter = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.BinarySetOp(
                                WatchlistOperationMode.INTERSECTION,
                                new WatchlistTarget.Persisted(a.id()),
                                new WatchlistTarget.Persisted(b.id())
                        ),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Intersection List")),
                        Set.of()
                )
        );
        assertThat(inter.addedMediaIds()).containsExactly(bladeRunner.id());

        WatchlistOperationResult diff = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.BinarySetOp(
                                WatchlistOperationMode.DIFFERENCE,
                                new WatchlistTarget.Persisted(a.id()),
                                new WatchlistTarget.Persisted(b.id())
                        ),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Difference List")),
                        Set.of()
                )
        );
        assertThat(diff.addedMediaIds()).containsExactly(matrix.id(), severance.id());

        FilterCriteria sciFiMovies = FilterCriteria.builder()
                .genres(Set.of(Genre.SCI_FI))
                .mediaTypes(Set.of(MediaType.MOVIE))
                .query("rating >= 8.5")
                .build();
        WatchlistOperationResult filteredSlice = executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.FilterSlice(new WatchlistTarget.Persisted(a.id()), sciFiMovies),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Top Sci-Fi Movies")),
                        Set.of()
                )
        );
        assertThat(filteredSlice.addedMediaIds()).containsExactly(matrix.id());
    }

    @Test
    void enforcesOwaspAccessControlAndLimits() {
        Watchlist bobPrivate = Watchlist.create(bob.id(), "Bob Private", List.of(matrix.id()), T0);
        Watchlist officialList = Watchlist.createOfficial(bob.id(), "Official", List.of(matrix.id()), T0);
        Watchlist aliceList = Watchlist.create(alice.id(), "Alice List", List.of(bladeRunner.id()), T0);
        watchlistRepo.save(bobPrivate);
        watchlistRepo.save(officialList);
        watchlistRepo.save(aliceList);

        assertThatThrownBy(() -> previewUseCase.execute(
                null,
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(aliceList.id())),
                        null,
                        Set.of())))
                .isInstanceOf(UnauthorizedException.class);

        assertThatThrownBy(() -> previewUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(bobPrivate.id())),
                        null,
                        Set.of())))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(aliceList.id())),
                        new OperationDestination.ExistingWatchlist(officialList.id()),
                        Set.of())))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(aliceList.id())),
                        new OperationDestination.ExistingWatchlist(bobPrivate.id()),
                        Set.of())))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> executeUseCase.execute(
                alice.id(),
                new WatchlistOperationCommand(
                        new WatchlistOperationSpec.Copy(new WatchlistTarget.Persisted(aliceList.id())),
                        new OperationDestination.NewWatchlist(WatchlistName.of("Alice List")),
                        Set.of())))
                .isInstanceOf(DuplicateResourceException.class);

        assertThatThrownBy(() -> batchRemoveUseCase.execute(
                alice.id(), officialList.id(), List.of(matrix.id())))
                .isInstanceOf(ForbiddenException.class);
    }

    private static MediaItem media(
            String imdbId,
            String title,
            int year,
            String rating,
            MediaType type,
            Set<Genre> genres
    ) {
        return MediaItem.builder(MediaId.random(), title, type)
                .imdbId(new ImdbId(imdbId))
                .originalTitle(title)
                .director("Director")
                .releaseYear(new ReleaseYear(year))
                .imdbRating(Rating.of(rating))
                .imdbVotes(10_000)
                .runtimeMinutes(120)
                .originalLanguage("en")
                .originCountry("US")
                .rated("PG-13")
                .genres(genres)
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(T0)
                .build();
    }
}
