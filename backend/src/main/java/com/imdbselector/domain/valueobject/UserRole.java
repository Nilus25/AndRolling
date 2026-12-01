package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum UserRole {
    USER,
    ADMIN;

    public static UserRole fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return USER;
        }
        return UserRole.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }
}
