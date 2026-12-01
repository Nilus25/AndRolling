package com.imdbselector.application.usecase;

import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.domain.exception.ResourceNotFoundException;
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
}
