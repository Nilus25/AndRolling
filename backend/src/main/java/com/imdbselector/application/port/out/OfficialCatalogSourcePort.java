package com.imdbselector.application.port.out;

import java.util.List;

public interface OfficialCatalogSourcePort {
    record OfficialWatchlistSource(String name, byte[] csvBytes) {
    }

    List<OfficialWatchlistSource> loadOfficialWatchlists();
}
