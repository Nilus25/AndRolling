package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.tag.AttachCommunityTagUseCase;
import com.imdbselector.application.usecase.tag.SearchCommunityTagsUseCase;
import com.imdbselector.application.usecase.tag.VoteCommunityTagUseCase;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.CommunityTagDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;

public final class CommunityTagController {
    private final SearchCommunityTagsUseCase searchCommunityTags;
    private final AttachCommunityTagUseCase attachCommunityTag;
    private final VoteCommunityTagUseCase voteCommunityTag;
    private final AuthRequestContext authContext;

    public CommunityTagController(
            SearchCommunityTagsUseCase searchCommunityTags,
            AttachCommunityTagUseCase attachCommunityTag,
            VoteCommunityTagUseCase voteCommunityTag,
            AuthRequestContext authContext
    ) {
        this.searchCommunityTags = Objects.requireNonNull(searchCommunityTags, "searchCommunityTags must not be null");
        this.attachCommunityTag = Objects.requireNonNull(attachCommunityTag, "attachCommunityTag must not be null");
        this.voteCommunityTag = Objects.requireNonNull(voteCommunityTag, "voteCommunityTag must not be null");
        this.authContext = Objects.requireNonNull(authContext, "authContext must not be null");
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/tags/community", ctx -> {
            UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            String query = ctx.queryParam("q");
            if (query == null) {
                query = ctx.queryParam("query");
            }
            Integer limit = FilterCriteriaParser.parseOptionalInt("limit", ctx.queryParam("limit"));
            List<CommunityTagDtos.CommunityTagOptionResponse> options = searchCommunityTags
                    .execute(query, limit)
                    .stream()
                    .map(CommunityTagDtos.CommunityTagOptionResponse::from)
                    .toList();
            if (actorId == null) {
                ctx.header("Cache-Control", "public, max-age=60");
            } else {
                ctx.header("Cache-Control", "no-store");
            }
            ctx.json(options);
        });

        app.post("/api/media/{mediaId}/tags", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            CommunityTagDtos.AttachTagRequest req = ctx.bodyAsClass(CommunityTagDtos.AttachTagRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            AttachCommunityTagUseCase.Result result = attachCommunityTag.execute(
                    actorId, mediaId, req.slug(), req.label());
            ctx.status(200).json(CommunityTagDtos.AttachTagResponse.from(result));
        });

        app.put("/api/media/{mediaId}/tags/{slug}/vote", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            String slug = ctx.pathParam("slug");
            CommunityTagDtos.VoteTagRequest req = ctx.bodyAsClass(CommunityTagDtos.VoteTagRequest.class);
            if (req == null || req.vote() == null) {
                throw new IllegalArgumentException("Vote value (-1, 0, or 1) is required");
            }
            int rawVote = req.vote();
            if (rawVote < -1 || rawVote > 1) {
                throw new IllegalArgumentException("Vote must be -1, 0, or 1");
            }
            VoteCommunityTagUseCase.Result result = voteCommunityTag.execute(
                    actorId, mediaId, slug, (short) rawVote);
            ctx.json(CommunityTagDtos.VoteTagResponse.from(result));
        });

        app.delete("/api/media/{mediaId}/tags/{slug}/vote", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            String slug = ctx.pathParam("slug");
            VoteCommunityTagUseCase.Result result = voteCommunityTag.execute(
                    actorId, mediaId, slug, (short) 0);
            ctx.json(CommunityTagDtos.VoteTagResponse.from(result));
        });
    }
}
