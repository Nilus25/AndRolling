package com.imdbselector.application.usecase.seo;

import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GetSitemapUseCaseTest {

    @Test
    void buildsShardedIndexStaticAndTitleSitemapsWithAlternates() {
        MediaId matrixId = new MediaId(UUID.fromString("11111111-1111-4111-8111-111111111111"));
        WatchlistId listId = new WatchlistId(UUID.fromString("22222222-2222-4222-8222-222222222222"));

        CatalogSeoReadPort stubPort = new CatalogSeoReadPort() {
            @Override
            public long countIndexableMedia() {
                return 10_005L;
            }

            @Override
            public List<SitemapMediaEntry> findSitemapMediaPage(int offset, int limit) {
                if (offset == 0) {
                    return List.of(new SitemapMediaEntry(
                            matrixId,
                            "The Matrix",
                            new ReleaseYear(1999),
                            Instant.parse("2026-06-01T00:00:00Z")
                    ));
                }
                return List.of();
            }

            @Override
            public List<SitemapWatchlistEntry> findSitemapPublicWatchlists() {
                return List.of(new SitemapWatchlistEntry(
                        listId,
                        "Sci-Fi & Classics",
                        Instant.parse("2026-06-02T00:00:00Z")
                ));
            }

            @Override
            public Optional<PublicWatchlistSeoDetails> findPublicWatchlistDetails(WatchlistId id, int previewLimit) {
                return Optional.empty();
            }
        };

        GetSitemapUseCase useCase = new GetSitemapUseCase(stubPort, "https://androlling.duckdns.org", false);

        String indexXml = useCase.buildIndexXml();
        assertThat(indexXml).contains("<loc>https://androlling.duckdns.org/sitemap-static.xml</loc>");
        assertThat(indexXml).contains("<loc>https://androlling.duckdns.org/sitemap-titles-0.xml</loc>");
        assertThat(indexXml).contains("<loc>https://androlling.duckdns.org/sitemap-titles-1.xml</loc>");

        String staticXml = useCase.buildStaticXml();
        assertThat(staticXml).contains("https://androlling.duckdns.org/browse");
        assertThat(staticXml).contains("https://androlling.duckdns.org/watchlist/sci-fi-classics-22222222-2222-4222-8222-222222222222");
        assertThat(staticXml).contains("hreflang=\"ca\"");

        String shard0 = useCase.buildTitleShardXml(0).orElseThrow();
        assertThat(shard0).contains("https://androlling.duckdns.org/title/the-matrix-1999-11111111-1111-4111-8111-111111111111");
        assertThat(shard0).contains("https://androlling.duckdns.org/ca/title/the-matrix-1999-11111111-1111-4111-8111-111111111111");
        assertThat(useCase.buildTitleShardXml(2)).isEmpty();
    }

    @Test
    void honorsNoIndexGuardrailWithEmptyUrlsets() {
        CatalogSeoReadPort emptyPort = new CatalogSeoReadPort() {
            @Override
            public long countIndexableMedia() {
                return 500L;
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
        };

        GetSitemapUseCase useCase = new GetSitemapUseCase(emptyPort, "https://staging.example.com", true);
        assertThat(useCase.buildIndexXml()).contains("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\"/>");
        assertThat(useCase.buildStaticXml()).doesNotContain("<url>");
    }
}
