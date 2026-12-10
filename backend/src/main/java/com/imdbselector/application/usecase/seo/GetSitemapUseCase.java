package com.imdbselector.application.usecase.seo;

import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.application.port.out.CatalogSeoReadPort.SitemapMediaEntry;
import com.imdbselector.application.port.out.CatalogSeoReadPort.SitemapWatchlistEntry;
import com.imdbselector.domain.valueobject.SeoSlug;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class GetSitemapUseCase {
    public static final int TITLES_PER_SHARD = 10_000;
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    private final CatalogSeoReadPort seoReadPort;
    private final String publicSiteUrl;
    private final boolean noIndex;

    public GetSitemapUseCase(CatalogSeoReadPort seoReadPort, String publicSiteUrl, boolean noIndex) {
        this.seoReadPort = Objects.requireNonNull(seoReadPort, "seoReadPort must not be null");
        this.publicSiteUrl = Objects.requireNonNull(publicSiteUrl, "publicSiteUrl must not be null");
        this.noIndex = noIndex;
    }

    public String buildIndexXml() {
        if (noIndex) {
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\"/>\n";
        }
        StringBuilder xml = new StringBuilder(1024);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<sitemapindex xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        appendSitemapLoc(xml, publicSiteUrl + "/sitemap-static.xml");
        long totalMedia = Math.max(0L, seoReadPort.countIndexableMedia());
        int shardCount = (int) ((totalMedia + TITLES_PER_SHARD - 1L) / TITLES_PER_SHARD);
        for (int page = 0; page < shardCount; page++) {
            appendSitemapLoc(xml, publicSiteUrl + "/sitemap-titles-" + page + ".xml");
        }
        xml.append("</sitemapindex>\n");
        return xml.toString();
    }

    public String buildStaticXml() {
        if (noIndex) {
            return emptyUrlset();
        }
        StringBuilder xml = new StringBuilder(4096);
        startUrlset(xml);
        appendLocalizedUrl(xml, "/", "/ca/", "1.0", "daily", null);
        appendLocalizedUrl(xml, "/browse", "/ca/browse", "0.8", "daily", null);
        appendLocalizedUrl(
                xml,
                "/how-to-export-imdb-watchlist",
                "/ca/how-to-export-imdb-watchlist",
                "0.9",
                "weekly",
                null
        );
        appendLocalizedUrl(xml, "/help", "/ca/help", "0.7", "weekly", null);
        List<SitemapWatchlistEntry> watchlists = seoReadPort.findSitemapPublicWatchlists();
        for (SitemapWatchlistEntry watchlist : watchlists) {
            String segment = SeoSlug.watchlistSegment(watchlist.id(), watchlist.name());
            appendLocalizedUrl(
                    xml,
                    "/watchlist/" + segment,
                    "/ca/watchlist/" + segment,
                    "0.7",
                    "daily",
                    watchlist.updatedAt()
            );
        }
        xml.append("</urlset>\n");
        return xml.toString();
    }

    public Optional<String> buildTitleShardXml(int page) {
        if (page < 0) {
            return Optional.empty();
        }
        if (noIndex) {
            return page == 0 ? Optional.of(emptyUrlset()) : Optional.empty();
        }
        long totalMedia = Math.max(0L, seoReadPort.countIndexableMedia());
        int shardCount = (int) ((totalMedia + TITLES_PER_SHARD - 1L) / TITLES_PER_SHARD);
        if (page >= shardCount) {
            return Optional.empty();
        }
        int offset = page * TITLES_PER_SHARD;
        List<SitemapMediaEntry> items = seoReadPort.findSitemapMediaPage(offset, TITLES_PER_SHARD);
        StringBuilder xml = new StringBuilder(items.size() * 256 + 256);
        startUrlset(xml);
        for (SitemapMediaEntry item : items) {
            String segment = SeoSlug.titleSegment(item.id(), item.title(), item.releaseYear());
            appendLocalizedUrl(
                    xml,
                    "/title/" + segment,
                    "/ca/title/" + segment,
                    "0.8",
                    "weekly",
                    item.updatedAt()
            );
        }
        xml.append("</urlset>\n");
        return Optional.of(xml.toString());
    }

    private static String emptyUrlset() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\"/>\n";
    }

    private static void startUrlset(StringBuilder xml) {
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\" ");
        xml.append("xmlns:xhtml=\"http://www.w3.org/1999/xhtml\">\n");
    }

    private static void appendSitemapLoc(StringBuilder xml, String loc) {
        xml.append("  <sitemap>\n");
        xml.append("    <loc>").append(escapeXml(loc)).append("</loc>\n");
        xml.append("  </sitemap>\n");
    }

    private void appendLocalizedUrl(
            StringBuilder xml,
            String enPath,
            String caPath,
            String priority,
            String changeFreq,
            Instant lastModified
    ) {
        String enUrl = publicSiteUrl + enPath;
        String caUrl = publicSiteUrl + caPath;
        appendUrlEntry(xml, enUrl, enUrl, caUrl, priority, changeFreq, lastModified);
        appendUrlEntry(xml, caUrl, enUrl, caUrl, priority, changeFreq, lastModified);
    }

    private static void appendUrlEntry(
            StringBuilder xml,
            String loc,
            String enUrl,
            String caUrl,
            String priority,
            String changeFreq,
            Instant lastModified
    ) {
        xml.append("  <url>\n");
        xml.append("    <loc>").append(escapeXml(loc)).append("</loc>\n");
        xml.append("    <xhtml:link rel=\"alternate\" hreflang=\"en\" href=\"").append(escapeXml(enUrl)).append("\" />\n");
        xml.append("    <xhtml:link rel=\"alternate\" hreflang=\"ca\" href=\"").append(escapeXml(caUrl)).append("\" />\n");
        xml.append("    <xhtml:link rel=\"alternate\" hreflang=\"x-default\" href=\"").append(escapeXml(enUrl)).append("\" />\n");
        if (lastModified != null) {
            xml.append("    <lastmod>").append(ISO_DATE.format(lastModified)).append("</lastmod>\n");
        }
        xml.append("    <changefreq>").append(changeFreq).append("</changefreq>\n");
        xml.append("    <priority>").append(priority).append("</priority>\n");
        xml.append("  </url>\n");
    }

    private static String escapeXml(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }
}
