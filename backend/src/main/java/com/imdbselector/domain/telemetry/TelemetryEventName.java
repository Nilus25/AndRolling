package com.imdbselector.domain.telemetry;

import java.util.Locale;

public enum TelemetryEventName {
    GUIDE_CTA_CLICK("guide_cta_click"),
    LANDING_ENTRY("landing_entry"),
    GUEST_PASS_ACTIVATED("guest_pass_activated"),
    AUTH_SIGNUP_COMPLETED("auth_signup_completed"),
    AUTH_LOGIN_COMPLETED("auth_login_completed"),
    WATCHLIST_LOADED("watchlist_loaded"),
    WATCHLIST_CSV_IMPORTED("watchlist_csv_imported"),
    FILTER_APPLIED("filter_applied"),
    SPIN_STARTED("spin_started"),
    SPIN_COMPLETED("spin_completed"),
    TITLE_ACTION("title_action");

    private final String wireName;

    TelemetryEventName(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public static TelemetryEventName fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Telemetry event name is required");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (TelemetryEventName value : values()) {
            if (value.wireName.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unsupported telemetry event name");
    }
}
