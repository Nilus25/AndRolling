package com.imdbselector.domain.valueobject;

import java.util.regex.Pattern;

public record LibrarySearchQuery(
        String query,
        TagSlug tagSlug,
        int limit,
        int offset,
        PublicWatchlistSort sort,
        PublicSearchCursor cursor
) {
    public static final int MIN_QUERY_LENGTH = 2;
    public static final int MAX_QUERY_LENGTH = 64;
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 20;
    public static final int MAX_OFFSET = 1000;
    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}");

    public LibrarySearchQuery {
        String normalizedQuery = query == null ? "" : query.trim();
        if (CONTROL_CHARS.matcher(normalizedQuery).find()) {
            throw new IllegalArgumentException("Search query must not contain control characters");
        }
        if (normalizedQuery.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("Search query must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        if (!normalizedQuery.isEmpty() && normalizedQuery.length() < MIN_QUERY_LENGTH) {
            throw new IllegalArgumentException("Search query must be at least " + MIN_QUERY_LENGTH + " characters");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Search limit must be between 1 and " + MAX_LIMIT);
        }
        if (offset < 0 || offset > MAX_OFFSET) {
            throw new IllegalArgumentException("Search offset must be between 0 and " + MAX_OFFSET);
        }
        PublicWatchlistSort resolvedSort = sort == null ? PublicWatchlistSort.MOST_LIKED : sort;
        if (cursor != null && cursor.sort() != resolvedSort) {
            throw new IllegalArgumentException("Search cursor does not match requested sort order");
        }
        query = normalizedQuery;
        sort = resolvedSort;
    }

    public LibrarySearchQuery(
            String query,
            TagSlug tagSlug,
            int limit,
            int offset
    ) {
        this(query, tagSlug, limit, offset, PublicWatchlistSort.MOST_LIKED, null);
    }
}
