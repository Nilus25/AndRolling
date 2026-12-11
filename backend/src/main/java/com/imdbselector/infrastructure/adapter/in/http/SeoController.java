package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.seo.GetSitemapUseCase;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase;
import com.imdbselector.application.usecase.seo.RenderPublicSeoPageUseCase.SeoPageResult;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.Objects;
import java.util.Optional;

public final class SeoController {
    private static final String XML_CONTENT_TYPE = "application/xml; charset=utf-8";
    private static final String HTML_CONTENT_TYPE = "text/html; charset=utf-8";
    private static final String PUBLIC_CACHE_HEADER = "public, max-age=300";
    private static final String NOT_FOUND_CACHE_HEADER = "no-store";

    private final GetSitemapUseCase getSitemap;
    private final RenderPublicSeoPageUseCase renderPublicSeoPage;

    public SeoController(
            GetSitemapUseCase getSitemap,
            RenderPublicSeoPageUseCase renderPublicSeoPage
    ) {
        this.getSitemap = Objects.requireNonNull(getSitemap, "getSitemap must not be null");
        this.renderPublicSeoPage = Objects.requireNonNull(renderPublicSeoPage, "renderPublicSeoPage must not be null");
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/seo/sitemap.xml", ctx -> {
            ctx.header("Cache-Control", PUBLIC_CACHE_HEADER);
            ctx.contentType(XML_CONTENT_TYPE).result(getSitemap.buildIndexXml());
        });
        app.get("/api/seo/sitemap-static.xml", ctx -> {
            ctx.header("Cache-Control", PUBLIC_CACHE_HEADER);
            ctx.contentType(XML_CONTENT_TYPE).result(getSitemap.buildStaticXml());
        });
        app.get("/api/seo/sitemap-titles/{shard}", this::handleTitleShard);
        app.get("/api/seo/title/{slugOrId}", ctx -> sendHtml(
                ctx,
                renderPublicSeoPage.renderTitle(ctx.pathParam("slugOrId"), "en")
        ));
        app.get("/api/seo/ca/title/{slugOrId}", ctx -> sendHtml(
                ctx,
                renderPublicSeoPage.renderTitle(ctx.pathParam("slugOrId"), "ca")
        ));
        app.get("/api/seo/watchlist/{slugOrId}", ctx -> sendHtml(
                ctx,
                renderPublicSeoPage.renderWatchlist(ctx.pathParam("slugOrId"), "en")
        ));
        app.get("/api/seo/ca/watchlist/{slugOrId}", ctx -> sendHtml(
                ctx,
                renderPublicSeoPage.renderWatchlist(ctx.pathParam("slugOrId"), "ca")
        ));
    }

    private void handleTitleShard(Context ctx) {
        Optional<Integer> page = parseShardPage(ctx.pathParam("shard"));
        if (page.isEmpty()) {
            ctx.header("Cache-Control", NOT_FOUND_CACHE_HEADER);
            ctx.status(404).contentType("text/plain; charset=utf-8").result("Not found");
            return;
        }
        Optional<String> xml = getSitemap.buildTitleShardXml(page.get());
        if (xml.isEmpty()) {
            ctx.header("Cache-Control", NOT_FOUND_CACHE_HEADER);
            ctx.status(404).contentType("text/plain; charset=utf-8").result("Not found");
            return;
        }
        ctx.header("Cache-Control", PUBLIC_CACHE_HEADER);
        ctx.contentType(XML_CONTENT_TYPE).result(xml.get());
    }

    private static void sendHtml(Context ctx, SeoPageResult result) {
        ctx.header("Cache-Control", result.statusCode() == 200 ? PUBLIC_CACHE_HEADER : NOT_FOUND_CACHE_HEADER);
        ctx.status(result.statusCode())
                .contentType(HTML_CONTENT_TYPE)
                .result(result.html());
    }

    private static Optional<Integer> parseShardPage(String rawShard) {
        if (rawShard == null || rawShard.isBlank()) {
            return Optional.empty();
        }
        String trimmed = rawShard.trim();
        if (trimmed.endsWith(".xml")) {
            trimmed = trimmed.substring(0, trimmed.length() - 4);
        }
        try {
            int parsed = Integer.parseInt(trimmed);
            return parsed >= 0 ? Optional.of(parsed) : Optional.empty();
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }
}
