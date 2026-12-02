package com.imdbselector.domain.telemetry;

public enum TelemetryRoute {
    HOME_EN("/"),
    HOME_CA("/ca/"),
    GUIDE_EN("/how-to-export-imdb-watchlist"),
    GUIDE_CA("/ca/how-to-export-imdb-watchlist"),
    HELP_EN("/help"),
    HELP_CA("/ca/help"),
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
