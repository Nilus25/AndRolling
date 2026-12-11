package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.VirtualWatchlistReadPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistSubscriptionRepository;
import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.UserController;

import java.time.Clock;
import java.util.Set;

public final class TestFixtures {
    private TestFixtures() {
    }

    public static MediaItem movie(String imdbId, String title, String director, Genre... genres) {
        return media(imdbId, title, director, null, null, MediaType.MOVIE, genres);
    }

    public static MediaItem media(
            String imdbId,
            String title,
            String director,
            ReleaseYear year,
            Rating rating,
            MediaType mediaType,
            Genre... genres
    ) {
        return MediaItem.builder(MediaId.random(), title, mediaType)
                .imdbId(imdbId == null ? null : new ImdbId(imdbId))
                .director(director)
                .releaseYear(year)
                .imdbRating(rating)
                .genres(genres == null ? Set.of() : Set.of(genres))
                .source(MetadataSource.CSV)
                .build();
    }

    public static GetWatchlistItemsUseCase getWatchlistItems(
            WatchlistRepository wlRepo,
            WatchlistSubscriptionRepository subRepo,
            MediaItemRepository mediaRepo,
            UserRepository userRepo
    ) {
        return new GetWatchlistItemsUseCase(
                wlRepo, subRepo, mediaRepo, userRepo, null, null, null, null, null,
                RegionCode.of("ES"), ScoreSourcePreference.OMDB
        );
    }

    public static GetWatchlistItemsUseCase getWatchlistItems(
            WatchlistRepository wlRepo,
            WatchlistSubscriptionRepository subRepo,
            MediaItemRepository mediaRepo,
            UserRepository userRepo,
            ReviewRepository reviewRepo,
            VirtualWatchlistReadPort virtualPort,
            ScoreSourcePreference preference
    ) {
        return new GetWatchlistItemsUseCase(
                wlRepo, subRepo, mediaRepo, userRepo, reviewRepo, virtualPort, null, null, null,
                RegionCode.of("ES"), preference
        );
    }

    public static SelectRandomMediaUseCase selectRandomMedia(
            WatchlistRepository wlRepo,
            WatchlistSubscriptionRepository subRepo,
            MediaItemRepository mediaRepo,
            UserRepository userRepo,
            TransactionPort tx,
            CinemaRoulette roulette,
            Clock clock
    ) {
        return new SelectRandomMediaUseCase(
                wlRepo, subRepo, mediaRepo, userRepo, null, null, null, RegionCode.of("ES"),
                tx, roulette, clock, ScoreSourcePreference.OMDB
        );
    }

    public static ImportWatchlistUseCase importWatchlist(
            WatchlistRepository wlRepo,
            MediaItemRepository mediaRepo,
            CsvWatchlistParserPort csvParser,
            TransactionPort tx,
            Clock clock
    ) {
        return new ImportWatchlistUseCase(
                wlRepo, mediaRepo, csvParser, null, null, null, null, tx, clock
        );
    }

    public static UpdateWatchlistUseCase updateWatchlist(
            WatchlistRepository wlRepo,
            MediaItemRepository mediaRepo,
            UserRepository userRepo,
            CsvWatchlistParserPort csvParser,
            TransactionPort tx,
            Clock clock
    ) {
        return new UpdateWatchlistUseCase(
                wlRepo, mediaRepo, userRepo, null, csvParser, null, null, tx, clock
        );
    }

    public static UserController userController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            ImportUserDataUseCase importUserData,
            ImportImdbRatingsUseCase importImdbRatings,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            AuthRequestContext authContext,
            Clock clock
    ) {
        return new UserController(
                getUserDetails,
                exportUserData,
                importUserData,
                importImdbRatings,
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                updateUserPreferences,
                updateUserSubscriptions,
                authContext,
                clock,
                UserController.DEFAULT_MAX_BACKUP_UPLOAD_BYTES,
                UserController.DEFAULT_MAX_LETTERBOXD_ZIP_BYTES
        );
    }
}
