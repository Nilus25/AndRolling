package com.imdbselector.domain.query;

import java.util.Locale;
import java.util.Optional;

public enum TextField {
    TITLE("title"),
    DIRECTOR("director"),
    KEYWORD("keyword"),
    PERSON("person"),
    ACTOR("actor"),
    WRITER("writer"),
    COMPOSER("composer"),
    CINEMATOGRAPHER("dop"),
    CREATOR("creator"),
    STUDIO("studio"),
    TAG("tag"),
    PROVIDER("provider"),
    COUNTRY("country"),
    LANGUAGE("lang"),
    CERTIFICATION("cert"),
    SERIES_STATUS("status"),
    AWARDS("awards");

    private final String canonicalName;

    TextField(String canonicalName) {
        this.canonicalName = canonicalName;
    }

    public String canonicalName() {
        return canonicalName;
    }

    public static Optional<TextField> fromToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace("-", "_");
        return switch (normalized) {
            case "title" -> Optional.of(TITLE);
            case "director", "directors" -> Optional.of(DIRECTOR);
            case "keyword", "keywords", "text" -> Optional.of(KEYWORD);
            case "person", "people", "cast", "crew" -> Optional.of(PERSON);
            case "actor", "actors", "star", "stars" -> Optional.of(ACTOR);
            case "writer", "writers" -> Optional.of(WRITER);
            case "composer", "composers", "music" -> Optional.of(COMPOSER);
            case "dop", "cinematographer", "cinematography" -> Optional.of(CINEMATOGRAPHER);
            case "creator", "creators", "showrunner" -> Optional.of(CREATOR);
            case "studio", "studios", "network", "networks", "company" -> Optional.of(STUDIO);
            case "tag", "tags", "topic", "theme" -> Optional.of(TAG);
            case "provider", "providers", "streaming", "platform", "service" -> Optional.of(PROVIDER);
            case "country", "countries", "origin", "origin_country" -> Optional.of(COUNTRY);
            case "lang", "language", "original_language" -> Optional.of(LANGUAGE);
            case "cert", "certification", "mpaa", "age" -> Optional.of(CERTIFICATION);
            case "status", "series_status" -> Optional.of(SERIES_STATUS);
            case "awards", "award", "oscar", "oscars" -> Optional.of(AWARDS);
            default -> Optional.empty();
        };
    }
}
