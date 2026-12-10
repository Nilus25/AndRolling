package com.imdbselector.application.usecase.seo;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase.SeoPageResult;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RenderPublicSeoPageUseCaseTest {

    @Test
    void rendersEscapedTitleHtmlWithCanonicalJsonLdAndOgTags() {
        MediaId mediaId = new MediaId(UUID.fromString("33333333-3333-4333-8333-333333333333"));
        MediaItem item = new MediaItem(
                mediaId,
                new ImdbId("tt0133093"),
                603L,
                "The Matrix <script>alert(1)</script>",
                "The Matrix",
                "Lana Wachowski",
                new ReleaseYear(1999),
                Rating.of(8.7),
                2100000,
                Rating.of(8.2),
                25000,
                null,
                null,
                136,
                MediaType.MOVIE,
                "/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg",
                "en",
                "US",
                "R",
                "A hacker learns the truth & fights back.",
                "https://www.imdb.com/title/tt0133093/",
                Set.of(Genre.ACTION, Genre.SCI_FI),
                MetadataSource.TMDB,
                null,
                BigDecimal.ZERO,
                0,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        MediaDetails details = new MediaDetails(
                item,
                null,
                List.of(new CastMember(Person.discovered(2975L, "Keanu Reeves", null), (short) 0)),
                List.of(),
                List.of(),
                null,
                List.of()
        );

        CatalogEnrichmentReadPort mediaReadPort = (id, region) -> id.equals(mediaId) ? Optional.of(details) : Optional.empty();
        CatalogSeoReadPort seoReadPort = new EmptySeoPort();

        RenderPublicSeoPageUseCase useCase = new RenderPublicSeoPageUseCase(
                mediaReadPort,
                seoReadPort,
                "https://androlling.duckdns.org",
                false
        );

        SeoPageResult result = useCase.renderTitle(mediaId.value().toString(), "en");
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.html()).doesNotContain("<script>alert(1)</script>");
        assertThat(result.html()).contains("\\u003cscript\\u003ealert(1)\\u003c/script\\u003e");
        assertThat(result.html()).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(result.html()).contains("rel=\"canonical\" href=\"https://androlling.duckdns.org/title/the-matrix-script-alert-1-script-1999-33333333-3333-4333-8333-333333333333\"");
        assertThat(result.html()).contains("https://image.tmdb.org/t/p/w780/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg");
        assertThat(result.html()).contains("\"@type\":\"Movie\"");
        assertThat(result.html()).contains("\"Keanu Reeves\"");
    }

    @Test
    void returnsNotFoundNoIndexForPrivateOrMissingWatchlist() {
        WatchlistId privateId = new WatchlistId(UUID.fromString("44444444-4444-4444-8444-444444444444"));
        CatalogSeoReadPort seoPort = new EmptySeoPort();
        RenderPublicSeoPageUseCase useCase = new RenderPublicSeoPageUseCase(
                (id, region) -> Optional.empty(),
                seoPort,
                "https://androlling.duckdns.org",
                false
        );

        SeoPageResult result = useCase.renderWatchlist("my-private-list-" + privateId.value(), "ca");
        assertThat(result.statusCode()).isEqualTo(404);
        assertThat(result.html()).contains("name=\"robots\" content=\"noindex, nofollow\"");
        assertThat(result.html()).contains("<html lang=\"ca\">");
    }

    private static final class EmptySeoPort implements CatalogSeoReadPort {
        @Override
        public long countIndexableMedia() {
            return 0L;
        }

        @Override
        public List<SitemapMediaEntry> findSitemapMediaPage(int offset, int limit) {
            return List.of();
        }

        @Override
        public List<SitemapWatchlistEntry> findSitemapPublicWatchlists() {
            return List.of();
        }

        @Override
        public Optional<PublicWatchlistSeoDetails> findPublicWatchlistDetails(WatchlistId id, int previewLimit) {
            return Optional.empty();
        }
    }
}
