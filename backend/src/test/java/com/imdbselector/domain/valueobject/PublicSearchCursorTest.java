package com.imdbselector.domain.valueobject;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicSearchCursorTest {
    @Test
    void roundTripsKeysetCursorWithNanosecondPrecision() {
        Instant createdAt = Instant.parse("2026-06-15T12:34:56.789123Z");
        WatchlistId watchlistId = new WatchlistId(UUID.fromString("12345678-1234-4123-8123-123456789abc"));
        PublicSearchCursor original = new PublicSearchCursor(
                PublicWatchlistSort.MOST_LIKED,
                1,
                42,
                17,
                createdAt,
                watchlistId
        );

        String encoded = original.encode();
        PublicSearchCursor decoded = PublicSearchCursor.decode(encoded);

        assertThat(decoded).isEqualTo(original);
        assertThat(encoded).doesNotContain("=");
        assertThat(encoded).doesNotContain("+");
        assertThat(encoded).doesNotContain("/");
    }

    @Test
    void rejectsMalformedTamperedOrOversizedCursors() {
        assertThatThrownBy(() -> PublicSearchCursor.decode(""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PublicSearchCursor.decode("not!valid!base64"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PublicSearchCursor.decode("a".repeat(PublicSearchCursor.MAX_ENCODED_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);

        String badVersion = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("v2|MOST_LIKED|0|1|1|1700000000|0|12345678-1234-4123-8123-123456789abc".getBytes());
        assertThatThrownBy(() -> PublicSearchCursor.decode(badVersion))
                .isInstanceOf(IllegalArgumentException.class);

        String negativeCount = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("v1|MOST_LIKED|0|-1|0|1700000000|0|12345678-1234-4123-8123-123456789abc".getBytes());
        assertThatThrownBy(() -> PublicSearchCursor.decode(negativeCount))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void librarySearchQueryRejectsMismatchedSortCursor() {
        PublicSearchCursor newestCursor = new PublicSearchCursor(
                PublicWatchlistSort.NEWEST,
                0,
                0,
                0,
                Instant.parse("2026-06-15T12:00:00Z"),
                WatchlistId.random()
        );

        assertThatThrownBy(() -> new LibrarySearchQuery(
                "",
                null,
                20,
                0,
                PublicWatchlistSort.MOST_LIKED,
                newestCursor
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sort");
    }
}
