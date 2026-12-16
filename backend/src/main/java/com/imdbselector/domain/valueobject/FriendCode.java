package com.imdbselector.domain.valueobject;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public record FriendCode(String value) {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RAW_LENGTH = 8;
    private static final int GROUP_SIZE = 4;

    public FriendCode {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Friend code must not be blank");
        }
        String normalized = normalize(value);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid friend code format");
        }
        value = normalized;
    }

    public static FriendCode of(String raw) {
        return new FriendCode(raw);
    }

    public static Optional<FriendCode> tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalize(raw);
        return normalized == null ? Optional.empty() : Optional.of(new FriendCode(normalized));
    }

    public static FriendCode generate(SecureRandom random) {
        Objects.requireNonNull(random, "random must not be null");
        StringBuilder builder = new StringBuilder(RAW_LENGTH + 1);
        for (int index = 0; index < RAW_LENGTH; index++) {
            if (index == GROUP_SIZE) {
                builder.append('-');
            }
            int charIndex = random.nextInt(ALPHABET.length());
            builder.append(ALPHABET.charAt(charIndex));
        }
        return new FriendCode(builder.toString());
    }

    private static String normalize(String raw) {
        String stripped = raw.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
        if (stripped.length() != RAW_LENGTH) {
            return null;
        }
        for (int index = 0; index < stripped.length(); index++) {
            if (ALPHABET.indexOf(stripped.charAt(index)) < 0) {
                return null;
            }
        }
        return stripped.substring(0, GROUP_SIZE) + "-" + stripped.substring(GROUP_SIZE);
    }
}
