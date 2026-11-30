package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistItemView;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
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

    public record WatchlistResponse(
            UUID id,
            String name,
            int itemCount,
            Instant updatedAt,
            boolean owned,
            String ownerName,
            String visibility,
            String shareCode,
            boolean official
    ) {
        public static WatchlistResponse from(WatchlistSummary summary) {
            return new WatchlistResponse(
                    summary.id().value(),
                    summary.name(),
                    summary.itemCount(),
                    summary.updatedAt(),
                    summary.owned(),
                    summary.ownerName(),
                    summary.visibility().name(),
                    summary.owned() ? summary.shareCode() : null,
                    summary.official()
            );
        }
    }

    public record WatchlistItemResponse(MediaItemResponse item, boolean seen) {
        public static WatchlistItemResponse from(WatchlistItemView view) {
            return new WatchlistItemResponse(MediaItemResponse.from(view.item()), view.seen());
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
            return new PagedWatchlistItemsResponse(
                    result.items().stream().map(WatchlistItemResponse::from).toList(),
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
