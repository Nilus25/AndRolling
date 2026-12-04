package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.admin.AdminOverview;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.SyncReport;

import java.time.Instant;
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

    public record AddCuratedTagRequest(String label) {
    }

    public record CreateAdminTagRequest(String label, Boolean curated) {
    }

    public record SetTagCuratedRequest(boolean curated) {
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
