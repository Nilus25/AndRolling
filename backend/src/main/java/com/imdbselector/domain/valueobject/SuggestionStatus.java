package com.imdbselector.domain.valueobject;

import java.util.Locale;

public enum SuggestionStatus {
    PENDING,
    ACCEPTED,
    DISMISSED;

    public static SuggestionStatus fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("SuggestionStatus must not be blank");
        }
        try {
            return SuggestionStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown SuggestionStatus: " + raw, ex);
        }
    }
}
