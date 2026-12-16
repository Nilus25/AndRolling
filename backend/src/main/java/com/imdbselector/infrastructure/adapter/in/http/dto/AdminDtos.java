package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.admin.AdminOverview;
import com.imdbselector.application.usecase.admin.ListRoomModerationItemsAdminUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.SyncReport;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AdminDtos {
    private AdminDtos() {
    }

    public record UpdateUserRoleRequest(String role) {
    }

    public record ResetUserPasswordRequest(String newPassword) {
    }

    public record RenameWatchlistRequest(String name) {
    }

    public record CreateAdminTagRequest(String label, Boolean curated) {
    }

    public record SetTagCuratedRequest(boolean curated) {
    }

    public record ModerateSuggestionRequest(String action) {
    }

    public record AdminModerationSuggestionResponse(
            UUID id,
            UUID watchlistId,
            String watchlistName,
            String watchlistVisibility,
            boolean officialWatchlist,
            String watchlistOwnerName,
            UUID mediaId,
            String mediaTitle,
            Integer mediaReleaseYear,
            String mediaType,
            UUID authorUserId,
            String authorName,
            String note,
            String status,
            int voteCount,
            Instant createdAt
    ) {
        public static AdminModerationSuggestionResponse from(
                ListRoomModerationItemsAdminUseCase.ModerationSuggestionItem item
        ) {
            return new AdminModerationSuggestionResponse(
                    item.id().value(),
                    item.watchlistId().value(),
                    item.watchlistName(),
                    item.watchlistVisibility().name(),
                    item.officialWatchlist(),
                    item.watchlistOwnerName(),
                    item.mediaId().value(),
                    item.mediaTitle(),
                    item.mediaReleaseYear(),
                    item.mediaType(),
                    item.authorUserId().value(),
                    item.authorName(),
                    item.note(),
                    item.status().name(),
                    item.voteCount(),
                    item.createdAt()
            );
        }
    }

    public record AdminModerationCommentResponse(
            UUID id,
            UUID watchlistId,
            String watchlistName,
            String watchlistVisibility,
            boolean officialWatchlist,
            String watchlistOwnerName,
            UUID authorUserId,
            String authorName,
            String body,
            boolean edited,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static AdminModerationCommentResponse from(
                ListRoomModerationItemsAdminUseCase.ModerationCommentItem item
        ) {
            return new AdminModerationCommentResponse(
                    item.id().value(),
                    item.watchlistId().value(),
                    item.watchlistName(),
                    item.watchlistVisibility().name(),
                    item.officialWatchlist(),
                    item.watchlistOwnerName(),
                    item.authorUserId().value(),
                    item.authorName(),
                    item.body(),
                    item.edited(),
                    item.createdAt(),
                    item.updatedAt()
            );
        }
    }

    public record AdminRoomModerationResponse(
            List<AdminModerationSuggestionResponse> suggestions,
            List<AdminModerationCommentResponse> comments
    ) {
        public static AdminRoomModerationResponse from(
                ListRoomModerationItemsAdminUseCase.ModerationQueueResult result
        ) {
            return new AdminRoomModerationResponse(
                    result.suggestions().stream().map(AdminModerationSuggestionResponse::from).toList(),
                    result.comments().stream().map(AdminModerationCommentResponse::from).toList()
            );
        }
    }

    public record AdminOverviewResponse(
            long totalUsers,
            long totalAdmins,
            long totalWatchlists,
            long officialWatchlists,
            long totalMediaItems
    ) {
        public static AdminOverviewResponse from(AdminOverview overview) {
            return new AdminOverviewResponse(
                    overview.totalUsers(),
                    overview.totalAdmins(),
                    overview.totalWatchlists(),
                    overview.officialWatchlists(),
                    overview.totalMediaItems()
            );
        }
    }

    public record AdminUserResponse(
            UUID id,
            String name,
            String role,
            Instant createdAt,
            int seenCount,
            int ownedWatchlistCount
    ) {
        public static AdminUserResponse from(UserRepository.AdminUserSummary summary) {
            return new AdminUserResponse(
                    summary.id().value(),
                    summary.name(),
                    summary.role().name(),
                    summary.createdAt(),
                    summary.seenCount(),
                    summary.ownedWatchlistCount()
            );
        }
    }

    public record CatalogSyncReportResponse(
            int backfilledCount,
            int discoveredCount,
            int omdbEnrichedCount
    ) {
        public static CatalogSyncReportResponse from(SyncReport report) {
            return new CatalogSyncReportResponse(
                    report.backfilledCount(),
                    report.discoveredCount(),
                    report.omdbEnrichedCount()
            );
        }
    }
}
