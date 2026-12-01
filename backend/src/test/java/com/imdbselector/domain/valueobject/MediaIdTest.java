package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.MediaItem;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaIdTest {

    @Test
    void parsesValidUuidAndRejectsNullOrInvalidValues() {
        MediaId generated = MediaId.random();
        assertThat(generated.value()).isNotNull();
        assertThat(MediaId.fromString(" " + generated.value() + " ")).isEqualTo(generated);

        assertThatThrownBy(() -> new MediaId(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> MediaId.fromString(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MediaId.fromString("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MediaId.fromString("not-a-uuid")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restrictsMediaTypeToFiveSupportedValuesAndGenreToTwentySeven() {
        assertThat(MediaType.values()).containsExactly(
                MediaType.MOVIE,
                MediaType.TV_SERIES,
                MediaType.TV_MOVIE,
                MediaType.SHORT,
                MediaType.TV_MINI_SERIES
        );
        assertThat(MediaType.tryFromLabel("Video")).isEmpty();
        assertThat(MediaType.tryFromLabel("TV Episode")).isEmpty();
        assertThat(MediaType.tryFromLabel("TV Mini Series")).contains(MediaType.TV_MINI_SERIES);
        assertThatThrownBy(() -> MediaType.fromLabel("Video")).isInstanceOf(IllegalArgumentException.class);

        assertThat(Genre.values()).hasSize(27);
        assertThat(Genre.tryFromLabel("Other")).isEmpty();
        assertThat(Genre.tryFromLabel("Sci-Fi")).contains(Genre.SCI_FI);
        assertThatThrownBy(() -> Genre.fromLabel("Other")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enforcesMediaItemBoundsAndComputesEffectiveRatingAndVotes() {
        MediaId tmdbOnlyId = new MediaId(UUID.randomUUID());
        MediaItem tmdbOnly = new MediaItem(
                tmdbOnlyId,
                null,
                550L,
                "Fight Club",
                null,
                "David Fincher",
                new ReleaseYear(1999),
                null,
                null,
                Rating.of("8.4"),
                28_000,
                80,
                67,
                139,
                MediaType.MOVIE,
                "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
                "en",
                "An insomniac office worker...",
                null,
                Set.of(Genre.DRAMA),
                MetadataSource.TMDB,
                null
        );

        assertThat(tmdbOnly.imdbId()).isNull();
        assertThat(tmdbOnly.imdbUrl()).isNull();
        assertThat(tmdbOnly.rating()).isEqualTo(Rating.of("8.4"));
        assertThat(tmdbOnly.numVotes()).isEqualTo(28_000);

        assertThatThrownBy(() -> new MediaItem(
                MediaId.random(),
                null,
                -1L,
                "Invalid",
                null,
                "",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                MediaType.MOVIE,
                null,
                null,
                null,
                null,
                Set.of(),
                MetadataSource.TMDB,
                null
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new MediaItem(
                MediaId.random(),
                null,
                10L,
                "Bad Score",
                null,
                "",
                null,
                null,
                null,
                null,
                null,
                101,
                null,
                null,
                MediaType.MOVIE,
                null,
                null,
                null,
                null,
                Set.of(),
                MetadataSource.COMPOSITE,
                null
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new MediaItem(
                MediaId.random(),
                null,
                10L,
                "Bad Runtime",
                null,
                "",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                5_001,
                MediaType.MOVIE,
                null,
                null,
                null,
                null,
                Set.of(),
                MetadataSource.TMDB,
                null
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
