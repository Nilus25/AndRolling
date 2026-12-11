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
        MediaItem tmdbOnly = MediaItem.builder(tmdbOnlyId, "Fight Club", MediaType.MOVIE)
                .tmdbId(550L)
                .director("David Fincher")
                .releaseYear(new ReleaseYear(1999))
                .tmdbRating(Rating.of("8.4"))
                .tmdbVotes(28_000)
                .rtCriticScore(80)
                .metacriticScore(67)
                .runtimeMinutes(139)
                .posterPath("/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg")
                .originalLanguage("en")
                .overview("An insomniac office worker...")
                .genres(Set.of(Genre.DRAMA))
                .source(MetadataSource.TMDB)
                .build();

        assertThat(tmdbOnly.imdbId()).isNull();
        assertThat(tmdbOnly.imdbUrl()).isNull();
        assertThat(tmdbOnly.rating()).isEqualTo(Rating.of("8.4"));
        assertThat(tmdbOnly.numVotes()).isEqualTo(28_000);

        assertThatThrownBy(() -> MediaItem.builder(MediaId.random(), "Invalid", MediaType.MOVIE)
                .tmdbId(-1L)
                .source(MetadataSource.TMDB)
                .build()).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> MediaItem.builder(MediaId.random(), "Bad Score", MediaType.MOVIE)
                .tmdbId(10L)
                .rtCriticScore(101)
                .source(MetadataSource.COMPOSITE)
                .build()).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> MediaItem.builder(MediaId.random(), "Bad Runtime", MediaType.MOVIE)
                .tmdbId(10L)
                .runtimeMinutes(5_001)
                .source(MetadataSource.TMDB)
                .build()).isInstanceOf(IllegalArgumentException.class);
    }
}
