package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record SuggestionNote(String value) {
    public static final int MAX_LENGTH = 300;

    public SuggestionNote {
        Objects.requireNonNull(value, "SuggestionNote must not be null");
        String cleaned = sanitizePlainText(value);
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("SuggestionNote must not be blank");
        }
        if (cleaned.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("SuggestionNote exceeds max length " + MAX_LENGTH);
        }
        value = cleaned;
    }

    public static SuggestionNote ofNullable(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = sanitizePlainText(raw);
        if (cleaned.isEmpty()) {
            return null;
        }
        return new SuggestionNote(cleaned);
    }

    static String sanitizePlainText(String raw) {
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder builder = new StringBuilder(normalized.length());
        for (int index = 0; index < normalized.length(); index++) {
            char ch = normalized.charAt(index);
            if (ch == '\n' || ch == '\t' || (!Character.isISOControl(ch))) {
                builder.append(ch);
            }
        }
        return builder.toString().trim();
    }
}
