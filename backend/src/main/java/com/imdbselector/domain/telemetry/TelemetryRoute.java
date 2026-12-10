package com.imdbselector.domain.telemetry;

public enum TelemetryRoute {
    HOME_EN("/"),
    HOME_CA("/ca/"),
    GUIDE_EN("/how-to-export-imdb-watchlist"),
    GUIDE_CA("/ca/how-to-export-imdb-watchlist"),
    HELP_EN("/help"),
    HELP_CA("/ca/help"),
    TITLE_EN("/title"),
    TITLE_CA("/ca/title"),
    WATCHLIST_EN("/watchlist"),
    WATCHLIST_CA("/ca/watchlist"),
    BROWSE_EN("/browse"),
    BROWSE_CA("/ca/browse"),
    ADMIN("/admin");

    private final String path;

    TelemetryRoute(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    public static TelemetryRoute fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Route is required");
        }
        String trimmed = raw.trim();
        if ("/index.html".equals(trimmed)) {
            return HOME_EN;
        }
        if ("/ca".equals(trimmed) || "/ca/index.html".equals(trimmed)) {
            return HOME_CA;
        }
        if ("/how-to-export-imdb-watchlist/".equals(trimmed) || "/how-to-export-imdb-watchlist/index.html".equals(trimmed)) {
            return GUIDE_EN;
        }
        if ("/ca/how-to-export-imdb-watchlist/".equals(trimmed) || "/ca/how-to-export-imdb-watchlist/index.html".equals(trimmed)) {
            return GUIDE_CA;
        }
        if ("/help/".equals(trimmed) || "/help/index.html".equals(trimmed)) {
            return HELP_EN;
        }
        if ("/ca/help/".equals(trimmed) || "/ca/help/index.html".equals(trimmed)) {
            return HELP_CA;
        }
        if ("/ca/title".equals(trimmed) || trimmed.startsWith("/ca/title/")) {
            return TITLE_CA;
        }
        if ("/title".equals(trimmed) || trimmed.startsWith("/title/")) {
            return TITLE_EN;
        }
        if ("/ca/watchlist".equals(trimmed) || trimmed.startsWith("/ca/watchlist/")) {
            return WATCHLIST_CA;
        }
        if ("/watchlist".equals(trimmed) || trimmed.startsWith("/watchlist/")) {
            return WATCHLIST_EN;
        }
        if ("/ca/browse".equals(trimmed) || "/ca/browse/".equals(trimmed) || "/ca/browse/index.html".equals(trimmed)) {
            return BROWSE_CA;
        }
        if ("/browse".equals(trimmed) || "/browse/".equals(trimmed) || "/browse/index.html".equals(trimmed)) {
            return BROWSE_EN;
        }
        if (trimmed.startsWith("/admin")) {
            return ADMIN;
        }
        for (TelemetryRoute route : values()) {
            if (route.path.equals(trimmed)) {
                return route;
            }
        }
        throw new IllegalArgumentException("Unsupported telemetry route");
    }
}
