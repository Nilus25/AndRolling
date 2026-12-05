package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.catalog.MediaDetailsView;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.MediaDetailsDtos;
import io.javalin.Javalin;

import java.util.Objects;

public final class MediaController {
    private final GetMediaDetailsUseCase getMediaDetails;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public MediaController(
            GetMediaDetailsUseCase getMediaDetails,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.getMediaDetails = Objects.requireNonNull(getMediaDetails, "getMediaDetails must not be null");
        this.authContext = Objects.requireNonNull(authContext, "authContext must not be null");
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference, "scoreSourcePreference must not be null");
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/media/{mediaId}/details", ctx -> {
            UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            RegionCode region = parseOptionalRegion(ctx.queryParam("region"));
            if (actorId != null) {
                ctx.header("Cache-Control", "no-store");
            }
            MediaDetailsView details = getMediaDetails.execute(actorId, mediaId, region)
                    .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + mediaId.value()));
            ctx.json(MediaDetailsDtos.MediaDetailsResponse.from(details, scoreSourcePreference));
        });
    }

    private static RegionCode parseOptionalRegion(String rawRegion) {
        if (rawRegion == null || rawRegion.isBlank()) {
            return null;
        }
        return RegionCode.of(rawRegion);
    }
}
