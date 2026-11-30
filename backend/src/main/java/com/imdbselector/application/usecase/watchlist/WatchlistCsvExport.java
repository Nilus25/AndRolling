package com.imdbselector.application.usecase.watchlist;

import java.util.Arrays;
import java.util.Objects;

/**
 * Generated CSV export payload with its download filename.
 */
public record WatchlistCsvExport(String filename, byte[] csvBytes) {
    public WatchlistCsvExport {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("filename must not be blank");
        }
        Objects.requireNonNull(csvBytes, "csvBytes must not be null");
        csvBytes = Arrays.copyOf(csvBytes, csvBytes.length);
    }

    @Override
    public byte[] csvBytes() {
        return Arrays.copyOf(csvBytes, csvBytes.length);
    }
}
