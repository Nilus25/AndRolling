package com.imdbselector.application.usecase.admin;

public record AdminOverview(
        long totalUsers,
        long totalAdmins,
        long totalWatchlists,
        long officialWatchlists,
        long totalMediaItems
) {
}
