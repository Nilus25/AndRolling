package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record RoomCommentBody(String value) {
    public static final int MAX_LENGTH = 1000;

    public RoomCommentBody {
        Objects.requireNonNull(value, "RoomCommentBody must not be null");
        String cleaned = SuggestionNote.sanitizePlainText(value);
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("RoomCommentBody must not be blank");
        }
        if (cleaned.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("RoomCommentBody exceeds max length " + MAX_LENGTH);
        }
        value = cleaned;
    }
}
