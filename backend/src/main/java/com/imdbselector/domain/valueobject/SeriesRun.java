package com.imdbselector.domain.valueobject;

public record SeriesRun(Integer seasons, Integer episodes, String status) {
    public static final int MAX_STATUS_LENGTH = 32;

    public SeriesRun {
        if (seasons != null && seasons < 0) {
            seasons = null;
        }
        if (episodes != null && episodes < 0) {
            episodes = null;
        }
        status = CatalogText.trimToNull(status, MAX_STATUS_LENGTH);
    }

    public static SeriesRun ofNullable(Integer seasons, Integer episodes, String status) {
        SeriesRun candidate = new SeriesRun(seasons, episodes, status);
        return candidate.isEmpty() ? null : candidate;
    }

    public boolean isEmpty() {
        return seasons == null && episodes == null && status == null;
    }
}
