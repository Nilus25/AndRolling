package com.imdbselector.infrastructure.adapter.out.csv;

import com.imdbselector.application.port.out.OfficialCatalogSourcePort;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads official curated watchlist CSV files listed in classpath /official/catalog.txt.
 */
public final class ClasspathOfficialCatalogSource implements OfficialCatalogSourcePort {
    private static final String CATALOG_INDEX_RESOURCE = "/official/catalog.txt";
    private static final String OFFICIAL_DIR_PREFIX = "/official/";

    @Override
    public List<OfficialWatchlistSource> loadOfficialWatchlists() {
        List<OfficialWatchlistSource> sources = new ArrayList<>();
        try (InputStream indexStream = ClasspathOfficialCatalogSource.class.getResourceAsStream(CATALOG_INDEX_RESOURCE)) {
            if (indexStream == null) {
                throw new IllegalStateException("Missing official catalog index resource: " + CATALOG_INDEX_RESOURCE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(indexStream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int separator = trimmed.indexOf('|');
                if (separator <= 0 || separator == trimmed.length() - 1) {
                    throw new IllegalStateException("Invalid official catalog entry: " + trimmed);
                }
                String displayName = trimmed.substring(0, separator).trim();
                String fileName = trimmed.substring(separator + 1).trim();
                if (displayName.isEmpty() || fileName.isEmpty()
                        || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
                    throw new IllegalStateException("Invalid official catalog entry: " + trimmed);
                }
                String resourcePath = OFFICIAL_DIR_PREFIX + fileName;
                try (InputStream csvStream = ClasspathOfficialCatalogSource.class.getResourceAsStream(resourcePath)) {
                    if (csvStream == null) {
                        throw new IllegalStateException("Missing official catalog CSV resource: " + resourcePath);
                    }
                    sources.add(new OfficialWatchlistSource(displayName, csvStream.readAllBytes()));
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read official catalog resources", ex);
        }
        return sources;
    }
}
