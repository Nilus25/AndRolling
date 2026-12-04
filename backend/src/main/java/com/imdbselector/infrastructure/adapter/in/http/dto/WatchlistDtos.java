package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.catalog.WatchlistImportReport;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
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
            List<SkippedImportItemResponse> skippedItems
    ) {
        public static WatchlistImportReportResponse from(WatchlistImportReport report) {
            if (report == null) {
                return null;
            }
            return new WatchlistImportReportResponse(
                    report.linkedCount(),
                    report.newlyCatalogedCount(),
                    report.skippedItems().stream().map(SkippedImportItemResponse::from).toList()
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
                    WatchlistImportReportResponse.from(report)
            );
        }
    }

    public record WatchlistItemResponse(MediaItemResponse item, boolean seen, boolean inProgress) {
        public static WatchlistItemResponse from(WatchlistItemView view) {
            return from(view, ScoreSourcePreference.OMDB);
        }

        public static WatchlistItemResponse from(WatchlistItemView view, ScoreSourcePreference preference) {
            return new WatchlistItemResponse(
                    MediaItemResponse.from(view.item(), preference, view.userRating(), view.lastWatchedAt()),
                    view.seen(),
                    view.inProgress()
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
}
