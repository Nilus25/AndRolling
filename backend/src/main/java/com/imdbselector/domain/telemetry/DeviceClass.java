package com.imdbselector.domain.telemetry;

import java.util.Locale;

public enum DeviceClass {
    MOBILE("mobile"),
    DESKTOP("desktop");

    private final String wireName;

    DeviceClass(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public static DeviceClass fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Device class is required");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (DeviceClass value : values()) {
            if (value.wireName.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unsupported device class");
    }
}
