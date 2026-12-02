package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserServiceTest {

    @Test
    void surfacesUnseenLastGeneratedPromptUntilMarkedAsSeen() {
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        MediaItem item = new MediaItem(MediaId.random(), new ImdbId("tt0111161"), "Shawshank", "Darabont",
                null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        mediaRepo.upsertAuthoritative(List.of(item));

        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        MarkMediaSeenUseCase markSeen = new MarkMediaSeenUseCase(
                userRepo, mediaRepo, new NoopTransactionPort(), Clock.systemUTC());

        User user = User.create("Nil");
        user.recordGenerated(item.id(), Instant.now());
        userRepo.save(user);

        assertThat(getDetails.execute(user.id()).unseenLastGeneratedPrompt()).contains(item);

        markSeen.execute(user.id(), item.id());
        assertThat(getDetails.execute(user.id()).unseenLastGeneratedPrompt()).isEmpty();
    }

    @Test
    void throwsNotFoundWhenMarkingUnknownMediaOrDeletingMissingUser() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        User user = User.create("Nil");
        userRepo.save(user);

        MarkMediaSeenUseCase markSeen = new MarkMediaSeenUseCase(
                userRepo, mediaRepo, new NoopTransactionPort(), Clock.systemUTC());
        assertThatThrownBy(() -> markSeen.execute(user.id(), MediaId.random()))
                .isInstanceOf(ResourceNotFoundException.class);

        DeleteUserUseCase deleteUser = new DeleteUserUseCase(
                userRepo,
                new InMemoryWatchlistRepository(),
                new InMemoryWatchlistSubscriptionRepository(),
                new NoopTransactionPort());
        assertThatThrownBy(() -> deleteUser.execute(UserId.random()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void tracksInProgressOnlyForEpisodicMediaAndPromotesToSeen() {
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        MediaItem series = new MediaItem(MediaId.random(), new ImdbId("tt0903747"), "Breaking Bad", "Gilligan",
                null, null, MediaType.TV_SERIES, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        MediaItem miniSeries = new MediaItem(MediaId.random(), new ImdbId("tt7366338"), "Chernobyl", "Mazin",
                null, null, MediaType.TV_MINI_SERIES, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        MediaItem movie = new MediaItem(MediaId.random(), new ImdbId("tt0111161"), "Shawshank", "Darabont",
                null, null, MediaType.MOVIE, null, Set.of(Genre.DRAMA), MetadataSource.CSV);
        mediaRepo.upsertAuthoritative(List.of(series, miniSeries, movie));

        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        User user = User.create("Nil");
        userRepo.save(user);

        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        StartMediaProgressUseCase startProgress = new StartMediaProgressUseCase(userRepo, mediaRepo, noopTx, clock);
        ClearMediaProgressUseCase clearProgress = new ClearMediaProgressUseCase(userRepo, noopTx);
        MarkMediaSeenUseCase markSeen = new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, clock);
        UnmarkMediaSeenUseCase unmarkSeen = new UnmarkMediaSeenUseCase(userRepo, noopTx);

        assertThatThrownBy(() -> startProgress.execute(user.id(), movie.id()))
                .isInstanceOf(UnprocessableEntityException.class);

        User afterSeries = startProgress.execute(user.id(), series.id());
        assertThat(afterSeries.inProgressMediaIds()).containsExactly(series.id());
        assertThat(afterSeries.seenMediaIds()).isEmpty();

        User afterMini = startProgress.execute(user.id(), miniSeries.id());
        assertThat(afterMini.inProgressMediaIds()).containsExactlyInAnyOrder(series.id(), miniSeries.id());

        User afterUnmarkAttempt = unmarkSeen.execute(user.id(), series.id());
        assertThat(afterUnmarkAttempt.inProgressMediaIds()).contains(series.id());

        User afterSeen = markSeen.execute(user.id(), series.id());
        assertThat(afterSeen.seenMediaIds()).containsExactly(series.id());
        assertThat(afterSeen.inProgressMediaIds()).containsExactly(miniSeries.id());

        assertThatThrownBy(() -> startProgress.execute(user.id(), series.id()))
                .isInstanceOf(DuplicateResourceException.class);

        User afterClear = clearProgress.execute(user.id(), miniSeries.id());
        assertThat(afterClear.inProgressMediaIds()).isEmpty();
    }
}
