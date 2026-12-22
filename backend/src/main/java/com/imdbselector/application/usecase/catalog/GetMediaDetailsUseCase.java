package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.tag.TitleTagSnapshotHelper;
import com.imdbselector.application.usecase.tag.TitleTagView;
import com.imdbselector.domain.model.CatalogNoiseFilters;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class GetMediaDetailsUseCase {
    private final CatalogEnrichmentReadPort enrichmentReadPort;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final CatalogSearchReadPort catalogSearchReadPort;
    private final CommunityTagRepository communityTagRepository;
    private final RegionCode defaultWatchRegion;

    public GetMediaDetailsUseCase(
            CatalogEnrichmentReadPort enrichmentReadPort,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            RegionCode defaultWatchRegion
    ) {
        this(enrichmentReadPort, userRepository, reviewRepository, null, null, defaultWatchRegion);
    }

    public GetMediaDetailsUseCase(
            CatalogEnrichmentReadPort enrichmentReadPort,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            CatalogSearchReadPort catalogSearchReadPort,
            RegionCode defaultWatchRegion
    ) {
        this(enrichmentReadPort, userRepository, reviewRepository, catalogSearchReadPort, null, defaultWatchRegion);
    }

    public GetMediaDetailsUseCase(
            CatalogEnrichmentReadPort enrichmentReadPort,
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            CatalogSearchReadPort catalogSearchReadPort,
            CommunityTagRepository communityTagRepository,
            RegionCode defaultWatchRegion
    ) {
        this.enrichmentReadPort = Objects.requireNonNull(enrichmentReadPort, "enrichmentReadPort must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.reviewRepository = Objects.requireNonNull(reviewRepository, "reviewRepository must not be null");
        this.catalogSearchReadPort = catalogSearchReadPort;
        this.communityTagRepository = communityTagRepository;
        this.defaultWatchRegion = Objects.requireNonNull(defaultWatchRegion, "defaultWatchRegion must not be null");
    }

    public Optional<MediaDetailsView> execute(UserId actorId, MediaId mediaId, RegionCode requestedRegion) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        RegionCode effectiveRegion = requestedRegion != null ? requestedRegion : defaultWatchRegion;

        Optional<MediaDetails> found = enrichmentReadPort.findDetails(mediaId, effectiveRegion);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        MediaDetails rawDetails = found.get();
        List<Studio> visibleStudios = rawDetails.studios().stream()
                .filter(studio -> !CatalogNoiseFilters.isIgnoredStudioName(studio.name()))
                .toList();
        MediaDetails details = new MediaDetails(
                rawDetails.item(),
                rawDetails.franchise(),
                rawDetails.cast(),
                rawDetails.crew(),
                visibleStudios,
                rawDetails.availability(),
                rawDetails.tags()
        );

        List<TitleTagView> tagViews = TitleTagSnapshotHelper.buildFromVisible(
                communityTagRepository, mediaId, actorId, details.tags());

        if (actorId == null) {
            return Optional.of(new MediaDetailsView(details, null, tagViews));
        }

        MediaDetailsView.UserMediaRelation relation = loadUserRelation(actorId, mediaId);
        return Optional.of(new MediaDetailsView(details, relation, tagViews));
    }

    private MediaDetailsView.UserMediaRelation loadUserRelation(UserId actorId, MediaId mediaId) {
        Optional<ProgressStatus> progress = userRepository.findMediaProgress(actorId, mediaId);
        boolean seen = progress.map(status -> status == ProgressStatus.SEEN).orElse(false);
        boolean inProgress = progress.map(status -> status == ProgressStatus.IN_PROGRESS).orElse(false);

        Optional<UserMediaRating> ratingOpt = reviewRepository.findUserRating(actorId, mediaId);
        BigDecimal userRating = ratingOpt.map(r -> r.rating().value()).orElse(null);

        List<Review> reviews = reviewRepository.findReviewsByUserAndMedia(actorId, mediaId);
        LocalDate lastWatchedAt = reviews.stream()
                .map(Review::watchedAt)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);

        List<WatchlistId> containingWatchlistIds = catalogSearchReadPort == null
                ? List.of()
                : catalogSearchReadPort.findOwnedWatchlistsContaining(actorId, mediaId);

        return new MediaDetailsView.UserMediaRelation(seen, inProgress, userRating, lastWatchedAt, containingWatchlistIds);
    }
}
