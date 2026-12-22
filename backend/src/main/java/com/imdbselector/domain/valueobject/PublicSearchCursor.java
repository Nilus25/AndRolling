package com.imdbselector.domain.valueobject;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public record PublicSearchCursor(
        PublicWatchlistSort sort,
        int matchRank,
        int primaryCount,
        int secondaryCount,
        Instant createdAt,
        WatchlistId watchlistId
) {
    public static final int MAX_ENCODED_LENGTH = 256;
    private static final String VERSION_PREFIX = "v1";
    private static final int EXPECTED_PARTS = 8;
    private static final int MAX_MATCH_RANK = 10;
    private static final Pattern BASE64_URL_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");

    public PublicSearchCursor {
        Objects.requireNonNull(sort, "sort must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        if (matchRank < 0 || matchRank > MAX_MATCH_RANK) {
            throw new IllegalArgumentException("Invalid cursor match rank");
        }
        if (primaryCount < 0 || secondaryCount < 0) {
            throw new IllegalArgumentException("Cursor counts must be non-negative");
        }
    }

    public String encode() {
        String payload = VERSION_PREFIX
                + "|" + sort.name()
                + "|" + matchRank
                + "|" + primaryCount
                + "|" + secondaryCount
                + "|" + createdAt.getEpochSecond()
                + "|" + createdAt.getNano()
                + "|" + watchlistId.value();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public static PublicSearchCursor decode(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Search cursor must not be blank");
        }
        String trimmed = rawToken.trim();
        if (trimmed.length() > MAX_ENCODED_LENGTH || !BASE64_URL_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid search cursor");
        }
        String decodedPayload;
        try {
            byte[] decodedBytes = Base64.getUrlDecoder().decode(trimmed);
            decodedPayload = new String(decodedBytes, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid search cursor", exception);
        }
        String[] parts = decodedPayload.split("\\|", -1);
        if (parts.length != EXPECTED_PARTS || !VERSION_PREFIX.equals(parts[0])) {
            throw new IllegalArgumentException("Invalid search cursor");
        }
        try {
            PublicWatchlistSort sort = PublicWatchlistSort.valueOf(parts[1]);
            int matchRank = Integer.parseInt(parts[2]);
            int primaryCount = Integer.parseInt(parts[3]);
            int secondaryCount = Integer.parseInt(parts[4]);
            long epochSecond = Long.parseLong(parts[5]);
            int nano = Integer.parseInt(parts[6]);
            if (nano < 0 || nano > 999_999_999) {
                throw new IllegalArgumentException("Invalid search cursor");
            }
            Instant createdAt = Instant.ofEpochSecond(epochSecond, nano);
            WatchlistId watchlistId = new WatchlistId(UUID.fromString(parts[7]));
            PublicSearchCursor cursor = new PublicSearchCursor(
                    sort,
                    matchRank,
                    primaryCount,
                    secondaryCount,
                    createdAt,
                    watchlistId
            );
            if (!cursor.encode().equals(trimmed)) {
                throw new IllegalArgumentException("Invalid search cursor");
            }
            return cursor;
        } catch (DateTimeException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid search cursor", exception);
        }
    }
}
