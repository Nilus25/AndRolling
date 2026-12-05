package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.user.UserDetails;
import com.imdbselector.application.usecase.user.UserExportData;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserSubscription;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {
    }

    public record UpdatePreferencesRequest(String queryFlavor, String watchRegion) {
        public UpdatePreferencesRequest(String queryFlavor) {
            this(queryFlavor, null);
        }
    }

    public record SubscriptionDto(int providerId, String regionCode) {
        public static SubscriptionDto from(UserSubscription subscription) {
            return new SubscriptionDto(subscription.providerId(), subscription.regionCode().value());
        }
    }

    public record UpdateSubscriptionsRequest(List<SubscriptionDto> subscriptions) {
    }

    public record UserResponse(
            UUID id,
            String name,
            String role,
            UUID lastGeneratedMediaId,
            Instant lastGeneratedAt,
            int seenCount,
            int inProgressCount,
            String queryFlavor,
            String watchRegion,
            List<SubscriptionDto> subscriptions
    ) {
        public static UserResponse from(User user) {
            return new UserResponse(
                    user.id().value(),
                    user.name(),
                    user.role().name(),
                    user.lastGeneratedMediaId() == null ? null : user.lastGeneratedMediaId().value(),
                    user.lastGeneratedAt(),
                    user.seenMediaIds().size(),
                    user.inProgressMediaIds().size(),
                    user.queryFlavor().name(),
                    user.watchRegion() == null ? null : user.watchRegion().value(),
                    user.subscriptions().stream()
                            .map(SubscriptionDto::from)
                            .sorted(java.util.Comparator.comparing((SubscriptionDto s) -> s.regionCode())
                                    .thenComparingInt(SubscriptionDto::providerId))
                            .toList()
            );
        }
    }

    public record UserDetailsResponse(
            UUID id,
            String name,
            String role,
            String queryFlavor,
            String watchRegion,
            List<SubscriptionDto> subscriptions,
            MediaItemResponse unseenLastGeneratedPrompt,
            List<MediaItemResponse> seenItems,
            List<MediaItemResponse> inProgressItems
    ) {
        public static UserDetailsResponse from(UserDetails details) {
            return new UserDetailsResponse(
                    details.user().id().value(),
                    details.user().name(),
                    details.user().role().name(),
                    details.user().queryFlavor().name(),
                    details.user().watchRegion() == null ? null : details.user().watchRegion().value(),
                    details.user().subscriptions().stream()
                            .map(SubscriptionDto::from)
                            .sorted(java.util.Comparator.comparing((SubscriptionDto s) -> s.regionCode())
                                    .thenComparingInt(SubscriptionDto::providerId))
                            .toList(),
                    details.unseenLastGeneratedPrompt().map(MediaItemResponse::from).orElse(null),
                    details.seenItems().stream().map(MediaItemResponse::from).toList(),
                    details.inProgressItems().stream().map(MediaItemResponse::from).toList()
            );
        }
    }

    public record UserExportResponse(
            Instant exportedAt,
            String username,
            Instant createdAt,
            UUID lastGeneratedMediaId,
            Instant lastGeneratedAt,
            List<MediaItemResponse> seenMovies,
            List<MediaItemResponse> inProgressItems,
            List<OwnedWatchlistExportResponse> ownedWatchlists,
            List<SubscribedWatchlistSummaryResponse> subscriptions,
            List<ReviewDtos.ReviewResponse> reviews,
            List<UserRatingExportResponse> ratings
    ) {
        public static UserExportResponse from(UserExportData data) {
            User user = data.user();
            return new UserExportResponse(
                    data.exportedAt(),
                    user.name(),
                    user.createdAt(),
                    user.lastGeneratedMediaId() == null ? null : user.lastGeneratedMediaId().value(),
                    user.lastGeneratedAt(),
                    data.seenMovies().stream().map(MediaItemResponse::from).toList(),
                    data.inProgressItems().stream().map(MediaItemResponse::from).toList(),
                    data.ownedWatchlists().stream().map(OwnedWatchlistExportResponse::from).toList(),
                    data.subscriptions().stream().map(SubscribedWatchlistSummaryResponse::from).toList(),
                    data.reviews().stream().map(ReviewDtos.ReviewResponse::from).toList(),
                    data.ratings().stream().map(UserRatingExportResponse::from).toList()
            );
        }
    }

    public record UserRatingExportResponse(
            UUID mediaId,
            BigDecimal rating,
            Instant updatedAt
    ) {
        public static UserRatingExportResponse from(UserMediaRating userRating) {
            return new UserRatingExportResponse(
                    userRating.mediaId().value(),
                    userRating.rating().value(),
                    userRating.updatedAt()
            );
        }
    }

    public record OwnedWatchlistExportResponse(
            UUID id,
            String name,
            String visibility,
            String shareCode,
            Instant createdAt,
            Instant updatedAt,
            List<MediaItemResponse> items
    ) {
        public static OwnedWatchlistExportResponse from(UserExportData.OwnedWatchlistExport export) {
            Watchlist wl = export.watchlist();
            return new OwnedWatchlistExportResponse(
                    wl.id().value(),
                    wl.name(),
                    wl.visibility().name(),
                    wl.shareCode(),
                    wl.createdAt(),
                    wl.updatedAt(),
                    export.items().stream().map(MediaItemResponse::from).toList()
            );
        }
    }

    public record SubscribedWatchlistSummaryResponse(
            UUID id,
            String name,
            String ownerName,
            String visibility,
            int itemCount,
            Instant updatedAt
    ) {
        public static SubscribedWatchlistSummaryResponse from(UserExportData.SubscribedWatchlistSummary summary) {
            Watchlist wl = summary.watchlist();
            return new SubscribedWatchlistSummaryResponse(
                    wl.id().value(),
                    wl.name(),
                    summary.ownerName(),
                    wl.visibility().name(),
                    wl.mediaItemIds().size(),
                    wl.updatedAt()
            );
        }
    }
}
