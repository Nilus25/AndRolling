package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ReleaseYear;

import java.util.List;
import java.util.Objects;

public final class GetFilterMetadataUseCase {
    private static final int POPULAR_TAGS_LIMIT = 80;

    public record FilterMetadata(
            List<String> genres,
            List<String> mediaTypes,
            int minYear,
            List<String> originCountries,
            List<String> originalLanguages,
            List<String> certifications,
            List<String> seriesStatuses,
            List<String> popularTags
    ) {
        public FilterMetadata(List<String> genres, List<String> mediaTypes, int minYear) {
            this(genres, mediaTypes, minYear, List.of(), List.of(), List.of(), List.of(), List.of());
        }

        public FilterMetadata(
                List<String> genres,
                List<String> mediaTypes,
                int minYear,
                List<String> originCountries,
                List<String> originalLanguages,
                List<String> certifications,
                List<String> seriesStatuses
        ) {
            this(genres, mediaTypes, minYear, originCountries, originalLanguages, certifications, seriesStatuses, List.of());
        }

        public FilterMetadata {
            popularTags = popularTags == null ? List.of() : List.copyOf(popularTags);
        }
    }

    private final MediaItemRepository mediaItemRepository;
    private final MediaFilterLookupPort mediaFilterLookupPort;

    public GetFilterMetadataUseCase(MediaItemRepository mediaItemRepository) {
        this(mediaItemRepository, null);
    }

    public GetFilterMetadataUseCase(
            MediaItemRepository mediaItemRepository,
            MediaFilterLookupPort mediaFilterLookupPort
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.mediaFilterLookupPort = mediaFilterLookupPort;
    }

    public FilterMetadata execute() {
        List<String> genres = mediaItemRepository.findDistinctGenres().stream()
                .map(Genre::label)
                .toList();
        List<String> mediaTypes = mediaItemRepository.findDistinctMediaTypes().stream()
                .map(MediaType::label)
                .toList();
        int minYear = mediaItemRepository.findMinReleaseYear().orElse(ReleaseYear.MIN_YEAR);
        List<String> originCountries = mediaFilterLookupPort == null
                ? List.of()
                : mediaFilterLookupPort.listAvailableOriginCountries().stream().sorted().toList();
        List<String> originalLanguages = mediaFilterLookupPort == null
                ? List.of()
                : mediaFilterLookupPort.listAvailableOriginalLanguages().stream().sorted().toList();
        List<String> certifications = mediaFilterLookupPort == null
                ? List.of()
                : mediaFilterLookupPort.listAvailableCertifications().stream().sorted().toList();
        List<String> seriesStatuses = mediaFilterLookupPort == null
                ? List.of()
                : mediaFilterLookupPort.listAvailableSeriesStatuses().stream().sorted().toList();
        List<String> popularTags = mediaFilterLookupPort == null
                ? List.of()
                : mediaFilterLookupPort.listPopularCommunityTagLabels(POPULAR_TAGS_LIMIT);
        return new FilterMetadata(
                genres,
                mediaTypes,
                minYear,
                originCountries,
                originalLanguages,
                certifications,
                seriesStatuses,
                popularTags
        );
    }
}
