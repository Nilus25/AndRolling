package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistImportPreview;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationPreview;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationResult;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.application.usecase.watchlist.BatchWatchlistItemsResult;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.WatchlistDiff;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WatchlistDtos {
    private WatchlistDtos() {
    }

    public record SubscribeCodeRequest(String shareCode) {
    }

    public record VisibilityRequest(String visibility) {
    }

    public record RenameWatchlistRequest(String name) {
    }

    public record CreateEmptyWatchlistRequest(String name) {
    }

    public record AddWatchlistItemRequest(String mediaId) {
    }

    public record AddWatchlistItemResponse(boolean added) {
    }

    public record WatchlistTagLinkDto(String parentSlug, String childSlug) {
        public static WatchlistTagLinkDto from(TagLink link) {
            return new WatchlistTagLinkDto(link.parentSlug().value(), link.childSlug().value());
        }
    }

    public record SetWatchlistTagsRequest(List<String> tagSlugs, List<WatchlistTagLinkDto> tagLinks) {
    }

    public record WatchlistTagResponse(String slug, String label, boolean curated) {
        public static WatchlistTagResponse from(Tag tag) {
            return new WatchlistTagResponse(tag.slug().value(), tag.label(), tag.curated());
        }
    }

    public record SetWatchlistTagsResponse(
            List<WatchlistTagResponse> tags,
            List<WatchlistTagLinkDto> tagLinks
    ) {
    }

    public record SkippedImportItemResponse(
            String imdbId,
            String title,
            String rawType,
            String reason
    ) {
        public static SkippedImportItemResponse from(WatchlistImportReport.SkippedImportItem item) {
            return new SkippedImportItemResponse(
                    item.imdbId(),
                    item.title(),
                    item.rawType(),
                    item.reason().name()
            );
        }
    }

    public record WatchlistImportReportResponse(
            int linkedCount,
            int newlyCatalogedCount,
            List<SkippedImportItemResponse> skippedItems,
            int seenApplied,
            int ratingsApplied,
            int reviewsAdded
    ) {
        public static WatchlistImportReportResponse from(WatchlistImportReport report) {
            if (report == null) {
                return null;
            }
            return new WatchlistImportReportResponse(
                    report.linkedCount(),
                    report.newlyCatalogedCount(),
                    report.skippedItems().stream().map(SkippedImportItemResponse::from).toList(),
                    report.seenApplied(),
                    report.ratingsApplied(),
                    report.reviewsAdded()
            );
        }
    }

    public record WatchlistImportPreviewResponse(
            int totalRows,
            int matchedInCatalog,
            int needsExternalLookup,
            boolean hasPersonalData,
            int watchStatusToAdd,
            int ratingsToAdd,
            int ratingsToUpdate,
            int reviewsToAdd,
            List<SkippedImportItemResponse> skippedItems,
            String suggestedName
    ) {
        public static WatchlistImportPreviewResponse from(WatchlistImportPreview preview) {
            return new WatchlistImportPreviewResponse(
                    preview.totalRows(),
                    preview.matchedInCatalog(),
                    preview.needsExternalLookup(),
                    preview.hasPersonalData(),
                    preview.watchStatusToAdd(),
                    preview.ratingsToAdd(),
                    preview.ratingsToUpdate(),
                    preview.reviewsToAdd(),
                    preview.skippedItems().stream().map(SkippedImportItemResponse::from).toList(),
                    preview.suggestedName()
            );
        }
    }

    public record WatchlistResponse(
            UUID id,
            String name,
            int itemCount,
            Instant updatedAt,
            boolean owned,
            String ownerName,
            String visibility,
            String shareCode,
            boolean official,
            boolean pinned,
            List<WatchlistTagResponse> tags,
            List<WatchlistTagLinkDto> tagLinks,
            WatchlistImportReportResponse importReport
    ) {
        public static WatchlistResponse from(WatchlistSummary summary) {
            return from(summary, null);
        }

        public static WatchlistResponse from(WatchlistSummary summary, WatchlistImportReport report) {
            return new WatchlistResponse(
                    summary.id().value(),
                    summary.name(),
                    summary.itemCount(),
                    summary.updatedAt(),
                    summary.owned(),
                    summary.ownerName(),
                    summary.visibility().name(),
                    summary.owned() ? summary.shareCode() : null,
                    summary.official(),
                    summary.pinned(),
                    summary.tags().stream().map(WatchlistTagResponse::from).toList(),
                    summary.tagLinks().stream().map(WatchlistTagLinkDto::from).toList(),
                    WatchlistImportReportResponse.from(report)
            );
        }
    }

    public record MatchedOfferResponse(
            int providerId,
            String providerName,
            String logoPath,
            String monetizationType,
            String regionCode
    ) {
        public static MatchedOfferResponse from(com.imdbselector.domain.valueobject.MatchedStreamingOffer offer) {
            return new MatchedOfferResponse(
                    offer.providerId(),
                    offer.providerName(),
                    offer.logoPath(),
                    offer.monetizationType().name(),
                    offer.regionCode().value()
            );
        }
    }

    public record WatchlistItemResponse(
            MediaItemResponse item,
            boolean seen,
            boolean inProgress,
            List<MatchedOfferResponse> matchedOffers,
            List<String> inOwnedWatchlistIds
    ) {
        public WatchlistItemResponse {
            matchedOffers = matchedOffers == null ? List.of() : List.copyOf(matchedOffers);
            inOwnedWatchlistIds = inOwnedWatchlistIds == null ? List.of() : List.copyOf(inOwnedWatchlistIds);
        }

        public WatchlistItemResponse(MediaItemResponse item, boolean seen, boolean inProgress) {
            this(item, seen, inProgress, List.of(), List.of());
        }

        public WatchlistItemResponse(
                MediaItemResponse item,
                boolean seen,
                boolean inProgress,
                List<MatchedOfferResponse> matchedOffers
        ) {
            this(item, seen, inProgress, matchedOffers, List.of());
        }

        public static WatchlistItemResponse from(WatchlistItemView view) {
            return from(view, ScoreSourcePreference.OMDB);
        }

        public static WatchlistItemResponse from(WatchlistItemView view, ScoreSourcePreference preference) {
            return new WatchlistItemResponse(
                    MediaItemResponse.from(view.item(), preference, view.userRating(), view.lastWatchedAt()),
                    view.seen(),
                    view.inProgress(),
                    view.matchedOffers().stream().map(MatchedOfferResponse::from).toList(),
                    view.inOwnedWatchlistIds().stream().map(id -> id.value().toString()).toList()
            );
        }
    }

    public record PagedWatchlistItemsResponse(
            List<WatchlistItemResponse> items,
            int page,
            int size,
            int totalItems,
            int totalPages,
            boolean hasMore,
            int unseenCount,
            BigDecimal avgRating,
            String topGenre
    ) {
        public static PagedWatchlistItemsResponse from(PagedWatchlistItems result) {
            return from(result, ScoreSourcePreference.OMDB);
        }

        public static PagedWatchlistItemsResponse from(
                PagedWatchlistItems result,
                ScoreSourcePreference preference
        ) {
            return new PagedWatchlistItemsResponse(
                    result.items().stream()
                            .map(view -> WatchlistItemResponse.from(view, preference))
                            .toList(),
                    result.page(),
                    result.size(),
                    result.totalItems(),
                    result.totalPages(),
                    result.hasMore(),
                    result.unseenCount(),
                    result.avgRating(),
                    result.topGenre()
            );
        }
    }

    public record WatchlistUpdatePreviewResponse(
            List<MediaItemResponse> added,
            List<MediaItemResponse> removed
    ) {
        public static WatchlistUpdatePreviewResponse from(WatchlistDiff diff) {
            return new WatchlistUpdatePreviewResponse(
                    diff.added().stream().map(MediaItemResponse::from).toList(),
                    diff.removed().stream().map(MediaItemResponse::from).toList()
            );
        }
    }

    public record VirtualWatchlistResponse(String id, String kind, int itemCount) {
        public static VirtualWatchlistResponse from(GetWatchlistLibraryUseCase.VirtualWatchlistSummary summary) {
            return new VirtualWatchlistResponse(summary.id(), summary.kind().name(), summary.itemCount());
        }
    }

    public record WatchlistLibraryResponse(
            List<WatchlistResponse> mine,
            List<WatchlistResponse> subscribed,
            List<WatchlistResponse> official,
            List<VirtualWatchlistResponse> virtualLists
    ) {
        public static WatchlistLibraryResponse from(GetWatchlistLibraryUseCase.WatchlistLibrary library) {
            return new WatchlistLibraryResponse(
                    library.mine().stream().map(WatchlistResponse::from).toList(),
                    library.subscribed().stream().map(WatchlistResponse::from).toList(),
                    library.official().stream().map(WatchlistResponse::from).toList(),
                    library.virtualLists().stream().map(VirtualWatchlistResponse::from).toList()
            );
        }
    }

    public record PublicWatchlistHitResponse(
            UUID id,
            String name,
            int itemCount,
            Instant updatedAt,
            String ownerName,
            boolean official,
            int subscriberCount,
            List<WatchlistTagResponse> tags
    ) {
        public static PublicWatchlistHitResponse from(PublicWatchlistSearchPort.PublicWatchlistHit hit) {
            return new PublicWatchlistHitResponse(
                    hit.id().value(),
                    hit.name(),
                    hit.itemCount(),
                    hit.updatedAt(),
                    hit.ownerName(),
                    hit.official(),
                    hit.subscriberCount(),
                    hit.tags().stream().map(WatchlistTagResponse::from).toList()
            );
        }
    }

    public record PublicWatchlistSearchResponse(
            List<PublicWatchlistHitResponse> official,
            List<PublicWatchlistHitResponse> community,
            boolean hasMore
    ) {
        public static PublicWatchlistSearchResponse from(PublicWatchlistSearchPort.PublicWatchlistSearchPage page) {
            return new PublicWatchlistSearchResponse(
                    page.official().stream().map(PublicWatchlistHitResponse::from).toList(),
                    page.community().stream().map(PublicWatchlistHitResponse::from).toList(),
                    page.hasMore()
            );
        }
    }

    public record FilterSliceRequest(
            BigDecimal minRating,
            BigDecimal maxRating,
            Integer minYear,
            Integer maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            List<String> genres,
            List<String> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            boolean startedOnly,
            String query,
            String quickSearch,
            List<String> originCountries,
            List<String> certifications,
            List<String> originalLanguages,
            Integer minSeasons,
            Integer maxSeasons,
            List<String> seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            List<UserDtos.SubscriptionDto> subscriptions
    ) {
    }

    public record WatchlistOperationRequest(
            String mode,
            String sourceA,
            String sourceB,
            FilterSliceRequest filter,
            String targetWatchlistId,
            String newWatchlistName,
            List<String> excludedMediaIds
    ) {
    }

    public record PreviewMediaItemResponse(
            UUID id,
            String imdbId,
            String title,
            Integer releaseYear,
            String mediaType,
            BigDecimal rating,
            String posterPath
    ) {
        public static PreviewMediaItemResponse from(MediaItem item, ScoreSourcePreference preference) {
            ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
            Rating effectiveRating = item.rating(effectivePreference);
            return new PreviewMediaItemResponse(
                    item.id().value(),
                    item.imdbId() == null ? null : item.imdbId().value(),
                    item.title(),
                    item.releaseYear() == null ? null : item.releaseYear().value(),
                    item.mediaType().label(),
                    effectiveRating == null ? null : effectiveRating.value(),
                    item.posterPath()
            );
        }
    }

    public record WatchlistOperationPreviewResponse(
            String mode,
            int sourceACount,
            int sourceBCount,
            int matchedCount,
            int newItemCount,
            int duplicateCount,
            boolean truncated,
            List<PreviewMediaItemResponse> newItems,
            List<PreviewMediaItemResponse> duplicateItems
    ) {
        public static WatchlistOperationPreviewResponse from(
                WatchlistOperationPreview preview,
                ScoreSourcePreference preference
        ) {
            return new WatchlistOperationPreviewResponse(
                    preview.mode().name(),
                    preview.sourceACount(),
                    preview.sourceBCount(),
                    preview.matchedCount(),
                    preview.newItemCount(),
                    preview.duplicateCount(),
                    preview.truncated(),
                    preview.newItems().stream()
                            .map(item -> PreviewMediaItemResponse.from(item, preference))
                            .toList(),
                    preview.duplicateItems().stream()
                            .map(item -> PreviewMediaItemResponse.from(item, preference))
                            .toList()
            );
        }
    }

    public record WatchlistOperationApplyResponse(
            WatchlistResponse watchlist,
            boolean createdNewWatchlist,
            List<UUID> addedMediaIds,
            int skippedDuplicateCount,
            int excludedCount
    ) {
        public static WatchlistOperationApplyResponse from(WatchlistOperationResult result) {
            return new WatchlistOperationApplyResponse(
                    WatchlistResponse.from(result.watchlist()),
                    result.createdNewWatchlist(),
                    result.addedMediaIds().stream().map(MediaId::value).toList(),
                    result.skippedDuplicateCount(),
                    result.excludedCount()
            );
        }
    }

    public record BatchWatchlistItemsRequest(List<String> mediaIds) {
    }

    public record BatchWatchlistItemsResponse(
            UUID watchlistId,
            List<UUID> affectedMediaIds,
            int totalItems
    ) {
        public static BatchWatchlistItemsResponse from(BatchWatchlistItemsResult result) {
            return new BatchWatchlistItemsResponse(
                    result.watchlistId().value(),
                    result.affectedMediaIds().stream().map(MediaId::value).toList(),
                    result.totalItems()
            );
        }
    }
}
