package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.catalog.MediaDetailsView;
import com.imdbselector.application.usecase.tag.TitleTagView;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class MediaDetailsDtos {
    private MediaDetailsDtos() {
    }

    public record SeriesRunResponse(
            Integer seasons,
            Integer episodes,
            String status
    ) {
        public static SeriesRunResponse from(SeriesRun run) {
            if (run == null) {
                return null;
            }
            return new SeriesRunResponse(run.seasons(), run.episodes(), run.status());
        }
    }

    public record FranchiseResponse(
            long tmdbCollectionId,
            String name,
            String posterPath,
            Integer partNumber,
            Integer totalParts
    ) {
        public static FranchiseResponse from(Franchise franchise, FranchisePlacement placement) {
            if (franchise == null) {
                return null;
            }
            Integer partNumber = placement == null ? null : placement.partNumber();
            return new FranchiseResponse(
                    franchise.tmdbCollectionId(),
                    franchise.name(),
                    franchise.posterPath(),
                    partNumber,
                    franchise.totalParts()
            );
        }
    }

    public record CastMemberResponse(
            long tmdbPersonId,
            String name,
            String profilePath,
            Integer billingOrder
    ) {
        public static CastMemberResponse from(CastMember castMember) {
            return new CastMemberResponse(
                    castMember.person().tmdbPersonId(),
                    castMember.person().name(),
                    castMember.person().profilePath(),
                    castMember.billingOrder() == null ? null : castMember.billingOrder().intValue()
            );
        }
    }

    public record CrewMemberResponse(
            long tmdbPersonId,
            String name,
            String profilePath,
            String job
    ) {
        public static CrewMemberResponse from(CrewMember crewMember) {
            return new CrewMemberResponse(
                    crewMember.person().tmdbPersonId(),
                    crewMember.person().name(),
                    crewMember.person().profilePath(),
                    crewMember.job().name()
            );
        }
    }

    public record StudioResponse(
            long tmdbCompanyId,
            String kind,
            String name,
            String logoPath
    ) {
        public static StudioResponse from(Studio studio) {
            return new StudioResponse(
                    studio.tmdbCompanyId(),
                    studio.kind().name(),
                    studio.name(),
                    studio.logoPath()
            );
        }
    }

    public record StreamingOfferResponse(
            int tmdbProviderId,
            String name,
            String logoPath,
            String offerType
    ) {
        public static StreamingOfferResponse from(StreamingOffer offer) {
            return new StreamingOfferResponse(
                    offer.service().tmdbProviderId(),
                    offer.service().name(),
                    offer.service().logoPath(),
                    offer.type().name()
            );
        }
    }

    public record RegionalAvailabilityResponse(
            String region,
            String justWatchLink,
            List<StreamingOfferResponse> offers
    ) {
        public static RegionalAvailabilityResponse from(RegionalAvailability availability) {
            if (availability == null) {
                return null;
            }
            List<StreamingOfferResponse> offers = availability.offers().stream()
                    .map(StreamingOfferResponse::from)
                    .toList();
            return new RegionalAvailabilityResponse(
                    availability.region().value(),
                    availability.justWatchLink(),
                    offers
            );
        }
    }

    public record UserMediaRelationResponse(
            boolean seen,
            boolean inProgress,
            BigDecimal userRating,
            LocalDate lastWatchedAt,
            List<String> containingWatchlistIds
    ) {
        public static UserMediaRelationResponse from(MediaDetailsView.UserMediaRelation relation) {
            if (relation == null) {
                return null;
            }
            List<String> watchlistIds = relation.containingWatchlistIds().stream()
                    .map(id -> id.value().toString())
                    .toList();
            return new UserMediaRelationResponse(
                    relation.seen(),
                    relation.inProgress(),
                    relation.userRating(),
                    relation.lastWatchedAt(),
                    watchlistIds
            );
        }
    }

    public record TitleTagResponse(
            String slug,
            String label,
            String source,
            int voteScore,
            int userVote,
            boolean hidden
    ) {
        public static TitleTagResponse from(CommunityTag communityTag) {
            return new TitleTagResponse(
                    communityTag.tag().slug().value(),
                    communityTag.tag().label(),
                    communityTag.tag().origin().name(),
                    communityTag.voteScore(),
                    0,
                    false
            );
        }

        public static TitleTagResponse from(TitleTagView view) {
            return new TitleTagResponse(
                    view.slug(),
                    view.label(),
                    view.source().name(),
                    view.voteScore(),
                    view.userVote(),
                    view.hidden()
            );
        }
    }

    public record MediaDetailsResponse(
            MediaItemResponse item,
            String tagline,
            String trailerYoutubeKey,
            BigDecimal popularity,
            String awardsText,
            SeriesRunResponse seriesRun,
            FranchiseResponse franchise,
            List<CastMemberResponse> cast,
            List<CrewMemberResponse> crew,
            List<StudioResponse> studios,
            RegionalAvailabilityResponse availability,
            UserMediaRelationResponse userState,
            List<TitleTagResponse> tags
    ) {
        public static MediaDetailsResponse from(MediaDetailsView view, ScoreSourcePreference scoreSourcePreference) {
            MediaDetails details = view.details();
            MediaItem item = details.item();
            MediaDetailsView.UserMediaRelation relation = view.userRelation();
            BigDecimal userRating = relation == null ? null : relation.userRating();
            LocalDate lastWatchedAt = relation == null ? null : relation.lastWatchedAt();

            return new MediaDetailsResponse(
                    MediaItemResponse.from(item, scoreSourcePreference, userRating, lastWatchedAt),
                    item.tagline(),
                    item.trailer() == null ? null : item.trailer().value(),
                    item.popularity(),
                    item.awardsText(),
                    SeriesRunResponse.from(item.seriesRun()),
                    FranchiseResponse.from(details.franchise(), item.franchise()),
                    details.cast().stream().map(CastMemberResponse::from).toList(),
                    details.crew().stream().map(CrewMemberResponse::from).toList(),
                    details.studios().stream()
                            .map(StudioResponse::from)
                            .toList(),
                    RegionalAvailabilityResponse.from(details.availability()),
                    UserMediaRelationResponse.from(relation),
                    view.tagViews().stream().map(TitleTagResponse::from).toList()
            );
        }
    }
}
