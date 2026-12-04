package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.RegionalAvailability;

import java.util.List;
import java.util.Objects;

public record MediaDetails(
        MediaItem item,
        Franchise franchise,
        List<CastMember> cast,
        List<CrewMember> crew,
        List<Studio> studios,
        RegionalAvailability availability,
        List<CommunityTag> tags
) {
    public MediaDetails {
        Objects.requireNonNull(item, "item must not be null");
        cast = cast == null ? List.of() : List.copyOf(cast);
        crew = crew == null ? List.of() : List.copyOf(crew);
        studios = studios == null ? List.of() : List.copyOf(studios);
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
