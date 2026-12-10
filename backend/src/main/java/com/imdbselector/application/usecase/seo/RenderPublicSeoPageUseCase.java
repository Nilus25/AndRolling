package com.imdbselector.application.usecase.seo;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.CatalogSeoReadPort;
import com.imdbselector.application.port.out.CatalogSeoReadPort.PublicWatchlistPreviewItem;
import com.imdbselector.application.port.out.CatalogSeoReadPort.PublicWatchlistSeoDetails;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.SeoSlug;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class RenderPublicSeoPageUseCase {
    private static final String SITE_NAME = "And... Rolling!";
    private static final int WATCHLIST_PREVIEW_LIMIT = 24;
    private static final int MAX_CAST_JSON_LD = 10;
    private static final Pattern SAFE_TMDB_PATH = Pattern.compile("^/[A-Za-z0-9._-]+$");

    private final CatalogEnrichmentReadPort mediaReadPort;
    private final CatalogSeoReadPort seoReadPort;
    private final String publicSiteUrl;
    private final boolean noIndex;
    private final RegionCode defaultRegion;

    public RenderPublicSeoPageUseCase(
            CatalogEnrichmentReadPort mediaReadPort,
            CatalogSeoReadPort seoReadPort,
            String publicSiteUrl,
            boolean noIndex
    ) {
        this(mediaReadPort, seoReadPort, publicSiteUrl, noIndex, RegionCode.of("ES"));
    }

    public RenderPublicSeoPageUseCase(
            CatalogEnrichmentReadPort mediaReadPort,
            CatalogSeoReadPort seoReadPort,
            String publicSiteUrl,
            boolean noIndex,
            RegionCode defaultRegion
    ) {
        this.mediaReadPort = Objects.requireNonNull(mediaReadPort, "mediaReadPort must not be null");
        this.seoReadPort = Objects.requireNonNull(seoReadPort, "seoReadPort must not be null");
        this.publicSiteUrl = Objects.requireNonNull(publicSiteUrl, "publicSiteUrl must not be null");
        this.noIndex = noIndex;
        this.defaultRegion = Objects.requireNonNull(defaultRegion, "defaultRegion must not be null");
    }

    public SeoPageResult renderTitle(String slugOrId, String rawLang) {
        String lang = normalizeLang(rawLang);
        Optional<MediaId> parsedId = SeoSlug.parseMediaId(slugOrId);
        if (parsedId.isEmpty()) {
            return notFoundPage(lang);
        }
        Optional<MediaDetails> found = mediaReadPort.findDetails(parsedId.get(), defaultRegion);
        if (found.isEmpty()) {
            return notFoundPage(lang);
        }
        MediaDetails details = found.get();
        MediaItem item = details.item();
        String segment = SeoSlug.titleSegment(item.id(), item.title(), item.releaseYear());
        String enUrl = publicSiteUrl + "/title/" + segment;
        String caUrl = publicSiteUrl + "/ca/title/" + segment;
        String canonicalUrl = "ca".equals(lang) ? caUrl : enUrl;

        String yearSuffix = item.releaseYear() != null ? " (" + item.releaseYear().value() + ")" : "";
        String pageTitle = "ca".equals(lang)
                ? item.title() + yearSuffix + " - On veure i fitxa | " + SITE_NAME
                : item.title() + yearSuffix + " - Where to Watch & Pick | " + SITE_NAME;
        String description = buildTitleDescription(item, lang);
        String imageUrl = resolveSafeImageUrl(item.posterPath(), item.backdropPath());
        String ogType = item.mediaType().isEpisodic() ? "video.tv_show" : "video.movie";
        String jsonLd = buildTitleJsonLd(details, canonicalUrl, imageUrl, description);
        String bodyHtml = buildTitleBodyHtml(details, lang, canonicalUrl, enUrl, caUrl);

        String html = buildDocumentHtml(
                lang,
                pageTitle,
                description,
                canonicalUrl,
                enUrl,
                caUrl,
                ogType,
                imageUrl,
                noIndex ? "noindex, nofollow" : "index, follow",
                jsonLd,
                bodyHtml
        );
        return new SeoPageResult(200, html);
    }

    public SeoPageResult renderWatchlist(String slugOrId, String rawLang) {
        String lang = normalizeLang(rawLang);
        Optional<WatchlistId> parsedId = SeoSlug.parseWatchlistId(slugOrId);
        if (parsedId.isEmpty()) {
            return notFoundPage(lang);
        }
        Optional<PublicWatchlistSeoDetails> found = seoReadPort.findPublicWatchlistDetails(
                parsedId.get(),
                WATCHLIST_PREVIEW_LIMIT
        );
        if (found.isEmpty()) {
            return notFoundPage(lang);
        }
        PublicWatchlistSeoDetails watchlist = found.get();
        String segment = SeoSlug.watchlistSegment(watchlist.id(), watchlist.name());
        String enUrl = publicSiteUrl + "/watchlist/" + segment;
        String caUrl = publicSiteUrl + "/ca/watchlist/" + segment;
        String canonicalUrl = "ca".equals(lang) ? caUrl : enUrl;

        String pageTitle = watchlist.name() + " | " + SITE_NAME;
        String description = buildWatchlistDescription(watchlist, lang);
        String imageUrl = resolveWatchlistImageUrl(watchlist.previewItems());
        String jsonLd = buildWatchlistJsonLd(watchlist, canonicalUrl, description, lang);
        String bodyHtml = buildWatchlistBodyHtml(watchlist, lang, canonicalUrl, enUrl, caUrl);

        String html = buildDocumentHtml(
                lang,
                pageTitle,
                description,
                canonicalUrl,
                enUrl,
                caUrl,
                "website",
                imageUrl,
                noIndex ? "noindex, nofollow" : "index, follow",
                jsonLd,
                bodyHtml
        );
        return new SeoPageResult(200, html);
    }

    private SeoPageResult notFoundPage(String lang) {
        String title = "ca".equals(lang)
                ? "Contingut no trobat | " + SITE_NAME
                : "Not Found | " + SITE_NAME;
        String description = "ca".equals(lang)
                ? "Aquesta fitxa o llista no esta disponible publicament."
                : "This title or watchlist is not publicly available.";
        String homeUrl = "ca".equals(lang) ? publicSiteUrl + "/ca/" : publicSiteUrl + "/";
        String bodyHtml = "<main class=\"container\">"
                + "<h1>" + escapeHtml(title) + "</h1>"
                + "<p>" + escapeHtml(description) + "</p>"
                + "<p><a href=\"" + escapeHtml(homeUrl) + "\">" + escapeHtml(SITE_NAME) + "</a></p>"
                + "</main>";
        String html = buildDocumentHtml(
                lang,
                title,
                description,
                homeUrl,
                publicSiteUrl + "/",
                publicSiteUrl + "/ca/",
                "website",
                publicSiteUrl + "/og-image.png",
                "noindex, nofollow",
                null,
                bodyHtml
        );
        return new SeoPageResult(404, html);
    }

    private static String normalizeLang(String rawLang) {
        return "ca".equalsIgnoreCase(rawLang) ? "ca" : "en";
    }

    private static String buildTitleDescription(MediaItem item, String lang) {
        if (item.overview() != null && !item.overview().isBlank()) {
            String trimmed = item.overview().trim();
            return trimmed.length() > 160 ? trimmed.substring(0, 157).trim() + "..." : trimmed;
        }
        String genres = item.genres().stream().map(Genre::label).limit(3).collect(Collectors.joining(", "));
        String year = item.releaseYear() != null ? " (" + item.releaseYear().value() + ")" : "";
        if ("ca".equals(lang)) {
            return genres.isEmpty()
                    ? item.title() + year + " a " + SITE_NAME + "."
                    : item.title() + year + " - " + genres + " a " + SITE_NAME + ".";
        }
        return genres.isEmpty()
                ? item.title() + year + " on " + SITE_NAME + "."
                : item.title() + year + " - " + genres + " on " + SITE_NAME + ".";
    }

    private static String buildWatchlistDescription(PublicWatchlistSeoDetails watchlist, String lang) {
        if ("ca".equals(lang)) {
            return "Explora la llista \"" + watchlist.name() + "\" (" + watchlist.totalItems()
                    + " titols) i gira la ruleta a " + SITE_NAME + ".";
        }
        return "Explore the \"" + watchlist.name() + "\" watchlist (" + watchlist.totalItems()
                + " titles) and spin the roulette on " + SITE_NAME + ".";
    }

    private String resolveSafeImageUrl(String posterPath, String backdropPath) {
        if (posterPath != null && SAFE_TMDB_PATH.matcher(posterPath.trim()).matches()) {
            return "https://image.tmdb.org/t/p/w780" + posterPath.trim();
        }
        if (backdropPath != null && SAFE_TMDB_PATH.matcher(backdropPath.trim()).matches()) {
            return "https://image.tmdb.org/t/p/w1280" + backdropPath.trim();
        }
        return publicSiteUrl + "/og-image.png";
    }

    private String resolveWatchlistImageUrl(List<PublicWatchlistPreviewItem> previewItems) {
        for (PublicWatchlistPreviewItem preview : previewItems) {
            if (preview.posterPath() != null && SAFE_TMDB_PATH.matcher(preview.posterPath().trim()).matches()) {
                return "https://image.tmdb.org/t/p/w780" + preview.posterPath().trim();
            }
        }
        return publicSiteUrl + "/og-image.png";
    }

    private String buildTitleJsonLd(MediaDetails details, String canonicalUrl, String imageUrl, String description) {
        MediaItem item = details.item();
        String schemaType = item.mediaType() == MediaType.TV_SERIES || item.mediaType() == MediaType.TV_MINI_SERIES
                ? "TVSeries"
                : "Movie";
        StringBuilder json = new StringBuilder(1024);
        json.append('{');
        appendJsonField(json, "@context", "https://schema.org", false);
        appendJsonField(json, "@type", schemaType, true);
        appendJsonField(json, "name", item.title(), true);
        appendJsonField(json, "url", canonicalUrl, true);
        appendJsonField(json, "image", imageUrl, true);
        appendJsonField(json, "description", description, true);
        if (item.releaseYear() != null) {
            appendJsonField(json, "datePublished", Integer.toString(item.releaseYear().value()), true);
        }
        if (item.runtimeMinutes() != null && item.runtimeMinutes() > 0) {
            appendJsonField(json, "duration", "PT" + item.runtimeMinutes() + "M", true);
        }
        if (!item.genres().isEmpty()) {
            json.append(",\"genre\":[");
            boolean first = true;
            for (Genre genre : item.genres()) {
                if (!first) {
                    json.append(',');
                }
                first = false;
                json.append('"').append(escapeJson(genre.label())).append('"');
            }
            json.append(']');
        }
        if (item.director() != null && !item.director().isBlank()) {
            json.append(",\"director\":{\"@type\":\"Person\",\"name\":\"")
                    .append(escapeJson(item.director()))
                    .append("\"}");
        }
        if (!details.cast().isEmpty()) {
            json.append(",\"actor\":[");
            int count = 0;
            for (CastMember member : details.cast()) {
                if (count >= MAX_CAST_JSON_LD) {
                    break;
                }
                if (count > 0) {
                    json.append(',');
                }
                json.append("{\"@type\":\"Person\",\"name\":\"")
                        .append(escapeJson(member.person().name()))
                        .append("\"}");
                count++;
            }
            json.append(']');
        }
        Rating rating = item.imdbRating() != null ? item.imdbRating() : item.tmdbRating();
        Integer votes = item.imdbRating() != null ? item.imdbVotes() : item.tmdbVotes();
        if (rating != null && votes != null && votes > 0) {
            json.append(",\"aggregateRating\":{\"@type\":\"AggregateRating\",\"ratingValue\":\"")
                    .append(escapeJson(rating.value().toPlainString()))
                    .append("\",\"bestRating\":\"10\",\"worstRating\":\"1\",\"ratingCount\":")
                    .append(votes)
                    .append('}');
        }
        if (item.imdbId() != null) {
            appendJsonField(json, "sameAs", "https://www.imdb.com/title/" + item.imdbId().value() + "/", true);
        }
        json.append('}');
        return json.toString();
    }

    private String buildWatchlistJsonLd(
            PublicWatchlistSeoDetails watchlist,
            String canonicalUrl,
            String description,
            String lang
    ) {
        String titlePrefix = "ca".equals(lang) ? "/ca/title/" : "/title/";
        StringBuilder json = new StringBuilder(1024);
        json.append('{');
        appendJsonField(json, "@context", "https://schema.org", false);
        appendJsonField(json, "@type", "CollectionPage", true);
        appendJsonField(json, "name", watchlist.name(), true);
        appendJsonField(json, "url", canonicalUrl, true);
        appendJsonField(json, "description", description, true);
        json.append(",\"mainEntity\":{\"@type\":\"ItemList\",\"numberOfItems\":")
                .append(watchlist.totalItems())
                .append(",\"itemListElement\":[");
        List<PublicWatchlistPreviewItem> items = watchlist.previewItems();
        for (int i = 0; i < items.size(); i++) {
            PublicWatchlistPreviewItem item = items.get(i);
            if (i > 0) {
                json.append(',');
            }
            String itemUrl = publicSiteUrl + titlePrefix
                    + SeoSlug.titleSegment(item.id(), item.title(), item.releaseYear());
            json.append("{\"@type\":\"ListItem\",\"position\":")
                    .append(i + 1)
                    .append(",\"name\":\"").append(escapeJson(item.title())).append('"')
                    .append(",\"url\":\"").append(escapeJson(itemUrl)).append('"')
                    .append('}');
        }
        json.append("]}");
        json.append('}');
        return json.toString();
    }

    private String buildTitleBodyHtml(
            MediaDetails details,
            String lang,
            String canonicalUrl,
            String enUrl,
            String caUrl
    ) {
        MediaItem item = details.item();
        String homeUrl = "ca".equals(lang) ? publicSiteUrl + "/ca/" : publicSiteUrl + "/";
        String browseUrl = "ca".equals(lang) ? publicSiteUrl + "/ca/browse" : publicSiteUrl + "/browse";
        StringBuilder body = new StringBuilder(1024);
        body.append("<main class=\"container\">");
        body.append("<nav class=\"crumbs\"><a href=\"").append(escapeHtml(homeUrl)).append("\">")
                .append(escapeHtml(SITE_NAME)).append("</a> · <a href=\"")
                .append(escapeHtml(browseUrl)).append("\">")
                .append("ca".equals(lang) ? "Cataleg" : "Catalog").append("</a></nav>");
        body.append("<h1>").append(escapeHtml(item.title()));
        if (item.releaseYear() != null) {
            body.append(" <span>(").append(item.releaseYear().value()).append(")</span>");
        }
        body.append("</h1>");
        body.append("<p class=\"meta\">").append(escapeHtml(item.mediaType().label()));
        if (!item.genres().isEmpty()) {
            String genres = item.genres().stream().map(Genre::label).collect(Collectors.joining(" · "));
            body.append(" · ").append(escapeHtml(genres));
        }
        if (item.runtimeMinutes() != null && item.runtimeMinutes() > 0) {
            body.append(" · ").append(item.runtimeMinutes()).append(" min");
        }
        body.append("</p>");
        if (item.overview() != null && !item.overview().isBlank()) {
            body.append("<p>").append(escapeHtml(item.overview())).append("</p>");
        }
        if (item.director() != null && !item.director().isBlank()) {
            body.append("<p><strong>").append("ca".equals(lang) ? "Direccio" : "Director").append(":</strong> ")
                    .append(escapeHtml(item.director())).append("</p>");
        }
        if (!details.cast().isEmpty()) {
            String castList = details.cast().stream()
                    .limit(MAX_CAST_JSON_LD)
                    .map(c -> c.person().name())
                    .collect(Collectors.joining(", "));
            body.append("<p><strong>").append("ca".equals(lang) ? "Repartiment" : "Cast").append(":</strong> ")
                    .append(escapeHtml(castList)).append("</p>");
        }
        body.append("<p class=\"actions\"><a class=\"btn\" href=\"").append(escapeHtml(canonicalUrl)).append("\">")
                .append("ca".equals(lang) ? "Obrir a And... Rolling!" : "Open in And... Rolling!")
                .append("</a> · <a href=\"").append(escapeHtml("ca".equals(lang) ? enUrl : caUrl)).append("\">")
                .append("ca".equals(lang) ? "English" : "Catala")
                .append("</a></p>");
        body.append("</main>");
        return body.toString();
    }

    private String buildWatchlistBodyHtml(
            PublicWatchlistSeoDetails watchlist,
            String lang,
            String canonicalUrl,
            String enUrl,
            String caUrl
    ) {
        String homeUrl = "ca".equals(lang) ? publicSiteUrl + "/ca/" : publicSiteUrl + "/";
        String titlePrefix = "ca".equals(lang) ? "/ca/title/" : "/title/";
        StringBuilder body = new StringBuilder(1024);
        body.append("<main class=\"container\">");
        body.append("<nav class=\"crumbs\"><a href=\"").append(escapeHtml(homeUrl)).append("\">")
                .append(escapeHtml(SITE_NAME)).append("</a></nav>");
        body.append("<h1>").append(escapeHtml(watchlist.name())).append("</h1>");
        body.append("<p class=\"meta\">").append(watchlist.totalItems()).append(' ')
                .append("ca".equals(lang) ? "titols" : "titles").append("</p>");
        if (!watchlist.previewItems().isEmpty()) {
            body.append("<ul>");
            for (PublicWatchlistPreviewItem item : watchlist.previewItems()) {
                String href = publicSiteUrl + titlePrefix
                        + SeoSlug.titleSegment(item.id(), item.title(), item.releaseYear());
                body.append("<li><a href=\"").append(escapeHtml(href)).append("\">")
                        .append(escapeHtml(item.title()));
                if (item.releaseYear() != null) {
                    body.append(" (").append(item.releaseYear().value()).append(')');
                }
                body.append("</a></li>");
            }
            body.append("</ul>");
        }
        body.append("<p class=\"actions\"><a class=\"btn\" href=\"").append(escapeHtml(canonicalUrl)).append("\">")
                .append("ca".equals(lang) ? "Obrir llista" : "Open watchlist")
                .append("</a> · <a href=\"").append(escapeHtml("ca".equals(lang) ? enUrl : caUrl)).append("\">")
                .append("ca".equals(lang) ? "English" : "Catala")
                .append("</a></p>");
        body.append("</main>");
        return body.toString();
    }

    private static String buildDocumentHtml(
            String lang,
            String title,
            String description,
            String canonicalUrl,
            String enUrl,
            String caUrl,
            String ogType,
            String imageUrl,
            String robots,
            String jsonLd,
            String bodyHtml
    ) {
        String ogLocale = "ca".equals(lang) ? "ca_ES" : "en_US";
        StringBuilder html = new StringBuilder(2048);
        html.append("<!doctype html>\n<html lang=\"").append(escapeHtml(lang)).append("\">\n<head>\n");
        html.append("  <meta charset=\"UTF-8\" />\n");
        html.append("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n");
        html.append("  <title>").append(escapeHtml(title)).append("</title>\n");
        html.append("  <meta name=\"description\" content=\"").append(escapeHtml(description)).append("\" />\n");
        html.append("  <meta name=\"robots\" content=\"").append(escapeHtml(robots)).append("\" />\n");
        html.append("  <link rel=\"canonical\" href=\"").append(escapeHtml(canonicalUrl)).append("\" />\n");
        html.append("  <link rel=\"alternate\" hreflang=\"en\" href=\"").append(escapeHtml(enUrl)).append("\" />\n");
        html.append("  <link rel=\"alternate\" hreflang=\"ca\" href=\"").append(escapeHtml(caUrl)).append("\" />\n");
        html.append("  <link rel=\"alternate\" hreflang=\"x-default\" href=\"").append(escapeHtml(enUrl)).append("\" />\n");
        html.append("  <meta property=\"og:site_name\" content=\"").append(escapeHtml(SITE_NAME)).append("\" />\n");
        html.append("  <meta property=\"og:type\" content=\"").append(escapeHtml(ogType)).append("\" />\n");
        html.append("  <meta property=\"og:title\" content=\"").append(escapeHtml(title)).append("\" />\n");
        html.append("  <meta property=\"og:description\" content=\"").append(escapeHtml(description)).append("\" />\n");
        html.append("  <meta property=\"og:url\" content=\"").append(escapeHtml(canonicalUrl)).append("\" />\n");
        html.append("  <meta property=\"og:image\" content=\"").append(escapeHtml(imageUrl)).append("\" />\n");
        html.append("  <meta property=\"og:locale\" content=\"").append(escapeHtml(ogLocale)).append("\" />\n");
        html.append("  <meta name=\"twitter:card\" content=\"summary_large_image\" />\n");
        html.append("  <meta name=\"twitter:title\" content=\"").append(escapeHtml(title)).append("\" />\n");
        html.append("  <meta name=\"twitter:description\" content=\"").append(escapeHtml(description)).append("\" />\n");
        html.append("  <meta name=\"twitter:image\" content=\"").append(escapeHtml(imageUrl)).append("\" />\n");
        if (jsonLd != null) {
            html.append("  <script type=\"application/ld+json\">").append(jsonLd).append("</script>\n");
        }
        html.append("  <style>body{background:#09090b;color:#f4f4f5;font-family:system-ui,-apple-system,sans-serif;line-height:1.6;margin:0;padding:24px}.container{max-width:720px;margin:0 auto}h1{color:#fff;margin-bottom:8px}a{color:#22d3ee}.meta{color:#a1a1aa;font-size:14px}.btn{display:inline-block;padding:8px 14px;border:1px solid #22d3ee;border-radius:8px;text-decoration:none}</style>\n");
        html.append("</head>\n<body>\n");
        html.append(bodyHtml).append('\n');
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private static void appendJsonField(StringBuilder json, String key, String value, boolean leadingComma) {
        if (leadingComma) {
            json.append(',');
        }
        json.append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"');
    }

    private static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '<' -> out.append("\\u003c");
                case '>' -> out.append("\\u003e");
                case '&' -> out.append("\\u0026");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        return out.toString();
    }

    private static String escapeHtml(String raw) {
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
                case '\'' -> out.append("&#39;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }

    public record SeoPageResult(int statusCode, String html) {
    }
}
