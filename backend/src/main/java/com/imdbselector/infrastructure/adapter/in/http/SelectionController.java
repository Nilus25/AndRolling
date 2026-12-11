package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.selection.SelectionResult;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.infrastructure.adapter.in.http.dto.SelectionDtos;
import io.javalin.Javalin;

import java.util.Objects;

public final class SelectionController {
    private final SelectRandomMediaUseCase selectRandomMedia;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public SelectionController(SelectRandomMediaUseCase selectRandomMedia, AuthRequestContext authContext) {
        this(selectRandomMedia, authContext, ScoreSourcePreference.OMDB);
    }

    public SelectionController(
            SelectRandomMediaUseCase selectRandomMedia,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.selectRandomMedia = Objects.requireNonNull(selectRandomMedia);
        this.authContext = Objects.requireNonNull(authContext);
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference);
    }

    public void registerRoutes(Javalin app) {
        app.post("/api/watchlists/{watchlistId}/select", ctx -> {
            UserId userId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            WatchlistTarget target = WatchlistTarget.parse(ctx.pathParam("watchlistId"));
            SelectionDtos.SelectRequest req = ctx.body().isBlank()
                    ? SelectionDtos.SelectRequest.empty()
                    : ctx.bodyAsClass(SelectionDtos.SelectRequest.class);
            if (req == null) {
                req = SelectionDtos.SelectRequest.empty();
            }

            FilterCriteria criteria = FilterCriteriaParser.fromTypedValues(
                    req.minRating(),
                    req.maxRating(),
                    req.minYear(),
                    req.maxYear(),
                    req.minRuntime(),
                    req.maxRuntime(),
                    req.minVotes(),
                    req.maxVotes(),
                    req.genres(),
                    req.mediaTypes(),
                    req.keywords(),
                    req.excludeSeen(),
                    req.startedOnly(),
                    req.query(),
                    req.quickSearch(),
                    req.originCountries(),
                    req.certifications(),
                    req.originalLanguages(),
                    req.minSeasons(),
                    req.maxSeasons(),
                    req.seriesStatuses(),
                    req.excludeSequels(),
                    req.onlyOnMySubscriptions(),
                    req.watchRegion(),
                    req.subscriptions()
            );
            SelectionResult result = selectRandomMedia.executeWithReel(target, userId, criteria);
            ctx.json(SelectionDtos.SelectionResponse.from(result, scoreSourcePreference));
        });
    }
}
