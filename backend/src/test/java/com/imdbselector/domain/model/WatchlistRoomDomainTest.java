package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WatchlistRoomDomainTest {
    private static final Instant T0 = Instant.parse("2026-12-16T12:00:00Z");

    @Test
    void roomCommentBodyStripsControlCharsAndEnforcesBounds() {
        RoomCommentBody body = new RoomCommentBody("  Hello\u0000\u0007\r\nWorld\t!  ");
        assertThat(body.value()).isEqualTo("Hello\nWorld\t!");

        assertThatThrownBy(() -> new RoomCommentBody("   \u0000\u0007  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RoomCommentBody("a".repeat(RoomCommentBody.MAX_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void suggestionNoteNormalizesNullableAndEnforcesBounds() {
        assertThat(SuggestionNote.ofNullable(null)).isNull();
        assertThat(SuggestionNote.ofNullable("   \u0000  ")).isNull();
        assertThat(SuggestionNote.ofNullable("Great\u0001 pitch\r\nhere").value()).isEqualTo("Great pitch\nhere");

        assertThatThrownBy(() -> SuggestionNote.ofNullable("x".repeat(SuggestionNote.MAX_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void suggestionStateTransitionsAndReopenWork() {
        UserId author = UserId.random();
        UserId owner = UserId.random();
        WatchlistSuggestion suggestion = WatchlistSuggestion.propose(
                WatchlistId.random(),
                MediaId.random(),
                author,
                SuggestionNote.ofNullable("Fits the theme"),
                T0
        );
        assertThat(suggestion.isPending()).isTrue();
        assertThat(suggestion.isAuthoredBy(author)).isTrue();

        suggestion.accept(owner, T0.plusSeconds(10));
        assertThat(suggestion.status()).isEqualTo(SuggestionStatus.ACCEPTED);
        assertThat(suggestion.resolvedByUserId()).isEqualTo(owner);
        assertThatThrownBy(() -> suggestion.dismiss(owner, T0.plusSeconds(20)))
                .isInstanceOf(IllegalStateException.class);

        suggestion.reopen();
        assertThat(suggestion.isPending()).isTrue();
        assertThat(suggestion.resolvedByUserId()).isNull();
        assertThat(suggestion.resolvedAt()).isNull();

        suggestion.dismiss(owner, T0.plusSeconds(30));
        assertThat(suggestion.status()).isEqualTo(SuggestionStatus.DISMISSED);
    }

    @Test
    void commentEditMarksEditedTimestamp() {
        WatchlistComment comment = WatchlistComment.create(
                WatchlistId.random(),
                UserId.random(),
                new RoomCommentBody("Initial note"),
                T0
        );
        assertThat(comment.isEdited()).isFalse();

        comment.edit(new RoomCommentBody("Updated note"), T0.plusSeconds(5));
        assertThat(comment.isEdited()).isTrue();
        assertThat(comment.body().value()).isEqualTo("Updated note");
    }

    @Test
    void watchlistRoomsEnabledAndOfficialItemsRespectAggregateGuards() {
        UserId owner = UserId.random();
        MediaId first = MediaId.random();
        MediaId second = MediaId.random();

        Watchlist userList = Watchlist.create(owner, "Sci-Fi", List.of(first), T0);
        assertThat(userList.roomsEnabled()).isTrue();
        userList.setRoomsEnabled(false, T0.plusSeconds(5));
        assertThat(userList.roomsEnabled()).isFalse();
        assertThatThrownBy(() -> userList.addOfficialItem(second, T0.plusSeconds(6)))
                .isInstanceOf(ForbiddenException.class);

        Watchlist officialList = Watchlist.createOfficial(owner, "Official Classics", List.of(first), T0);
        assertThat(officialList.roomsEnabled()).isTrue();
        assertThat(officialList.addOfficialItem(first, T0.plusSeconds(5))).isFalse();
        assertThat(officialList.addOfficialItem(second, T0.plusSeconds(5))).isTrue();
        assertThat(officialList.mediaItemIds()).containsExactly(first, second);
        assertThat(officialList.removeOfficialItem(second, T0.plusSeconds(10))).isTrue();
        assertThat(officialList.mediaItemIds()).containsExactly(first);
        officialList.setOfficialRoomsEnabled(false, T0.plusSeconds(15));
        assertThat(officialList.roomsEnabled()).isFalse();
    }
}
