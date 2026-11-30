package com.imdbselector.application.port.out;

import java.util.List;

/**
 * Outbound port providing official curated watchlist CSV sources for startup seeding.
 */
public interface OfficialCatalogSourcePort {
    record OfficialWatchlistSource(String name, byte[] csvBytes) {
    }

    List<OfficialWatchlistSource> loadOfficialWatchlists();
}
