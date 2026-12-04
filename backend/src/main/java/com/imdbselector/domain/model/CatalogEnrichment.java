package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CatalogEnrichment(
        String backdropPath,
        String tagline,
        YoutubeTrailerKey trailer,
        BigDecimal popularity,
        SeriesRun seriesRun,
        String awardsText,
        Franchise franchise,
        FranchisePlacement franchisePlacement,
        List<CastMember> cast,
        List<CrewMember> crew,
        List<Studio> studios,
        List<RegionalAvailability> availability,
        List<Tag> systemTags,
        Instant tmdbEnrichedAt,
        Instant tmdbExpiresAt
) {
    public static final int MAX_PATH_LENGTH = CatalogText.MAX_PATH_LENGTH;
    public static final int MAX_TAGLINE_LENGTH = 500;
    public static final int MAX_AWARDS_LENGTH = 500;
    public static final int MAX_TAG_LENGTH = Tag.MAX_LABEL_LENGTH;

    public CatalogEnrichment {
        backdropPath = CatalogText.trimToNull(backdropPath, MAX_PATH_LENGTH);
        tagline = CatalogText.trimToNull(tagline, MAX_TAGLINE_LENGTH);
        if (popularity != null && popularity.signum() < 0) {
            popularity = BigDecimal.ZERO;
        }
        awardsText = CatalogText.trimToNull(awardsText, MAX_AWARDS_LENGTH);
        if (franchise == null) {
            franchisePlacement = null;
        } else if (franchisePlacement == null) {
            franchisePlacement = new FranchisePlacement(franchise.tmdbCollectionId(), null);
        }
        cast = cast == null ? List.of() : List.copyOf(cast);
        crew = crew == null ? List.of() : List.copyOf(crew);
        studios = studios == null ? List.of() : List.copyOf(studios);
        availability = availability == null ? List.of() : List.copyOf(availability);
        systemTags = systemTags == null ? List.of() : List.copyOf(systemTags);
    }

    public static CatalogEnrichment empty() {
        return new CatalogEnrichment(
                null, null, null, null, null, null, null, null,
                List.of(), List.of(), List.of(), List.of(), List.of(), null, null
        );
    }

    public CatalogEnrichment withAwardsText(String newAwardsText) {
        return new CatalogEnrichment(
                backdropPath,
                tagline,
                trailer,
                popularity,
                seriesRun,
                newAwardsText,
                franchise,
                franchisePlacement,
                cast,
                crew,
                studios,
                availability,
                systemTags,
                tmdbEnrichedAt,
                tmdbExpiresAt
        );
    }

    public CatalogEnrichment withFranchise(Franchise resolvedFranchise, Integer partNumber) {
        FranchisePlacement placement = resolvedFranchise == null
                ? null
                : new FranchisePlacement(resolvedFranchise.tmdbCollectionId(), partNumber);
        return new CatalogEnrichment(
                backdropPath,
                tagline,
                trailer,
                popularity,
                seriesRun,
                awardsText,
                resolvedFranchise,
                placement,
                cast,
                crew,
                studios,
                availability,
                systemTags,
                tmdbEnrichedAt,
                tmdbExpiresAt
        );
    }

    public static String trimToNull(String value, int maxLength) {
        return CatalogText.trimToNull(value, maxLength);
    }
}
