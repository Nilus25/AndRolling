package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.tag.AttachCommunityTagUseCase;
import com.imdbselector.application.usecase.tag.SearchCommunityTagsUseCase;
import com.imdbselector.application.usecase.tag.VoteCommunityTagUseCase;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.CommunityTagController;
import io.javalin.Javalin;

record CommunityTagModule(
        SearchCommunityTagsUseCase searchCommunityTags,
        AttachCommunityTagUseCase attachCommunityTag,
        VoteCommunityTagUseCase voteCommunityTag
) {
    static CommunityTagModule create(InfrastructureModule infra) {
        return new CommunityTagModule(
                new SearchCommunityTagsUseCase(infra.communityTagRepo()),
                new AttachCommunityTagUseCase(
                        infra.mediaRepo(),
                        infra.communityTagRepo(),
                        infra.txManager(),
                        infra.clock()
                ),
                new VoteCommunityTagUseCase(
                        infra.mediaRepo(),
                        infra.communityTagRepo(),
                        infra.txManager(),
                        infra.clock()
                )
        );
    }

    void registerRoutes(Javalin app, AuthRequestContext authContext) {
        new CommunityTagController(
                searchCommunityTags,
                attachCommunityTag,
                voteCommunityTag,
                authContext
        ).registerRoutes(app);
    }
}
