package com.imdbselector.domain.valueobject;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SeoSlugTest {

    @Test
    void buildsAsciiSlugsAndParsesUuidSuffixes() {
        UUID rawId = UUID.fromString("123e4567-e89b-42d3-a456-556642440000");
        MediaId mediaId = new MediaId(rawId);

        assertThat(SeoSlug.slugifyTitle("The Matrix", new ReleaseYear(1999))).isEqualTo("the-matrix-1999");
        assertThat(SeoSlug.slugifyTitle("Am\u00e9lie: El destin!", new ReleaseYear(2001))).isEqualTo("amelie-el-destin-2001");
        assertThat(SeoSlug.titleSegment(mediaId, "The Matrix", new ReleaseYear(1999)))
                .isEqualTo("the-matrix-1999-123e4567-e89b-42d3-a456-556642440000");

        assertThat(SeoSlug.parseMediaId("the-matrix-1999-123e4567-e89b-42d3-a456-556642440000"))
                .contains(mediaId);
        assertThat(SeoSlug.parseMediaId("123e4567-e89b-42d3-a456-556642440000"))
                .contains(mediaId);
        assertThat(SeoSlug.parseMediaId("not-a-uuid")).isEmpty();
        assertThat(SeoSlug.parseMediaId("the-matrix123e4567-e89b-42d3-a456-556642440000")).isEmpty();
    }

    @Test
    void buildsWatchlistSegmentAndExtractsWatchlistId() {
        UUID rawId = UUID.fromString("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
        WatchlistId watchlistId = new WatchlistId(rawId);

        assertThat(SeoSlug.watchlistSegment(watchlistId, "IMDb Top 250 / Must-Watch!"))
                .isEqualTo("imdb-top-250-must-watch-aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
        assertThat(SeoSlug.parseWatchlistId("imdb-top-250-must-watch-aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"))
                .contains(watchlistId);
    }
}
