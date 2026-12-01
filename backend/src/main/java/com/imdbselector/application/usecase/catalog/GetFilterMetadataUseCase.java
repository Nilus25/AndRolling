package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ReleaseYear;

import java.util.List;
import java.util.Objects;

public final class GetFilterMetadataUseCase {
    public record FilterMetadata(List<String> genres, List<String> mediaTypes, int minYear) {
    }

    private final MediaItemRepository mediaItemRepository;

    public GetFilterMetadataUseCase(MediaItemRepository mediaItemRepository) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
    }

    public FilterMetadata execute() {
        List<String> genres = mediaItemRepository.findDistinctGenres().stream()
                .map(Genre::label)
                .toList();
        List<String> mediaTypes = mediaItemRepository.findDistinctMediaTypes().stream()
                .map(MediaType::label)
                .toList();
        int minYear = mediaItemRepository.findMinReleaseYear().orElse(ReleaseYear.MIN_YEAR);
        return new FilterMetadata(genres, mediaTypes, minYear);
    }
}
