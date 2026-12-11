package com.imdbselector.domain.query;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CatalogScopedQueryParser {
    private static final Pattern SCOPED_FIELD_QUERY_PATTERN = Pattern.compile("^([a-zA-Z_]+):\\s*(.+)$");
    private static final Set<String> SCOPED_FIELD_PREFIXES = Set.of(
            "tag", "genre", "person", "actor", "cast", "director", "writer",
            "composer", "cinematographer", "creator", "studio", "network",
            "collection", "franchise", "country", "lang", "language", "plot", "synopsis"
    );

    private CatalogScopedQueryParser() {
    }

    public static boolean isScopedFieldQuery(String query) {
        if (query == null || query.isBlank()) {
            return false;
        }
        Matcher matcher = SCOPED_FIELD_QUERY_PATTERN.matcher(query.trim());
        if (!matcher.matches()) {
            return false;
        }
        String field = matcher.group(1).toLowerCase(Locale.ROOT);
        String rawValue = matcher.group(2).trim();
        if (rawValue.length() >= 2 && rawValue.startsWith("\"") && rawValue.endsWith("\"")) {
            rawValue = rawValue.substring(1, rawValue.length() - 1).trim();
        }
        return !rawValue.isBlank() && SCOPED_FIELD_PREFIXES.contains(field);
    }
}
