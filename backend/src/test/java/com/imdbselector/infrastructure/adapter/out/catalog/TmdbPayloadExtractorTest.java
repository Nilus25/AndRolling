package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.valueobject.CreditRole;
import com.imdbselector.domain.valueobject.MonetizationType;
import com.imdbselector.domain.valueobject.StudioKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class TmdbPayloadExtractorTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-12-03T18:00:00Z");

    @Test
    void extractMovieEnrichmentCapturesNormalizedDataAndCapsKeywords() throws Exception {
        StringBuilder keywordsJson = new StringBuilder();
        for (int i = 1; i <= 20; i++) {
            if (i > 1) {
                keywordsJson.append(',');
            }
            keywordsJson.append("{\"id\":").append(i).append(",\"name\":\"Keyword ").append(i).append("\"}");
        }

        String json = """
                {
                  "backdrop_path": "/backdrop.jpg",
                  "tagline": "Fear is the mind-killer.",
                  "popularity": 145.6789,
                  "belongs_to_collection": {
                    "id": 726871,
                    "name": "Dune Collection",
                    "poster_path": "/col.jpg"
                  },
                  "videos": {
                    "results": [
                      {"site": "YouTube", "type": "Teaser", "key": "teaser123", "official": true},
                      {"site": "YouTube", "type": "Trailer", "key": "n9xhJrPXop4", "official": true}
                    ]
                  },
                  "release_dates": {
                    "results": [
                      {"iso_3166_1": "US", "release_dates": [{"certification": "PG-13"}]}
                    ]
                  },
                  "credits": {
                    "cast": [
                      {"id": 101, "name": "Timothee Chalamet", "profile_path": "/tc.jpg"},
                      {"id": 102, "name": "Rebecca Ferguson", "profile_path": "/rf.jpg"}
                    ],
                    "crew": [
                      {"id": 201, "name": "Denis Villeneuve", "job": "Director", "profile_path": "/dv.jpg"},
                      {"id": 202, "name": "Greig Fraser", "job": "Director of Photography"},
                      {"id": 203, "name": "Hans Zimmer", "job": "Original Music Composer"},
                      {"id": 204, "name": "Jon Spaihts", "job": "Screenplay"},
                      {"id": 205, "name": "Ignored Producer", "job": "Producer"}
                    ]
                  },
                  "production_companies": [
                    {"id": 923, "name": "Legendary Pictures", "logo_path": "/leg.png"}
                  ],
                  "watch/providers": {
                    "results": {
                      "ES": {
                        "link": "https://www.themoviedb.org/movie/438631/watch?locale=ES",
                        "flatrate": [
                          {"provider_id": 8, "provider_name": "Netflix", "logo_path": "/nf.jpg"}
                        ]
                      },
                      "XX_INVALID": {
                        "link": "http://insecure.example"
                      }
                    }
                  },
                  "keywords": {
                    "keywords": [%s]
                  }
                }
                """.formatted(keywordsJson);

        JsonNode root = OBJECT_MAPPER.readTree(json);
        CatalogEnrichment enrichment = TmdbPayloadExtractor.extractMovieEnrichment(root, FIXED_NOW);
        String certification = TmdbPayloadExtractor.extractMovieUsCertification(root);

        assertThat(certification).isEqualTo("PG-13");
        assertThat(enrichment.backdropPath()).isEqualTo("/backdrop.jpg");
        assertThat(enrichment.tagline()).isEqualTo("Fear is the mind-killer.");
        assertThat(enrichment.trailerYoutubeKey()).isEqualTo("n9xhJrPXop4");
        assertThat(enrichment.tmdbPopularity()).isEqualByComparingTo(new BigDecimal("145.679"));
        assertThat(enrichment.collection()).isNotNull();
        assertThat(enrichment.collection().tmdbCollectionId()).isEqualTo(726871L);
        assertThat(enrichment.credits())
                .extracting(CatalogEnrichment.CreditEntry::role)
                .containsExactlyInAnyOrder(
                        CreditRole.ACTOR,
                        CreditRole.ACTOR,
                        CreditRole.DIRECTOR,
                        CreditRole.DIRECTOR_OF_PHOTOGRAPHY,
                        CreditRole.ORIGINAL_MUSIC_COMPOSER,
                        CreditRole.WRITER
                );
        assertThat(enrichment.studios())
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.kind()).isEqualTo(StudioKind.PRODUCTION);
                    assertThat(s.name()).isEqualTo("Legendary Pictures");
                });
        assertThat(enrichment.watchRegions())
                .singleElement()
                .satisfies(r -> {
                    assertThat(r.regionCode()).isEqualTo("ES");
                    assertThat(r.justwatchLink()).startsWith("https://");
                    assertThat(r.providers()).singleElement().satisfies(p -> {
                        assertThat(p.tmdbProviderId()).isEqualTo(8);
                        assertThat(p.monetizationType()).isEqualTo(MonetizationType.FLATRATE);
                    });
                });
        assertThat(enrichment.tags()).hasSize(15);
        assertThat(enrichment.tmdbExpiresAt()).isEqualTo(FIXED_NOW.plus(180L, ChronoUnit.DAYS));
    }

    @Test
    void extractTvEnrichmentUsesAggregateCreditsCreatorsAndNetworks() throws Exception {
        String json = """
                {
                  "backdrop_path": "/tv_bg.jpg",
                  "number_of_seasons": 5,
                  "number_of_episodes": 62,
                  "status": "Ended",
                  "created_by": [
                    {"id": 66633, "name": "Vince Gilligan", "profile_path": "/vg.jpg"}
                  ],
                  "content_ratings": {
                    "results": [
                      {"iso_3166_1": "US", "rating": "TV-MA"}
                    ]
                  },
                  "aggregate_credits": {
                    "cast": [
                      {"id": 17419, "name": "Bryan Cranston", "profile_path": "/bc.jpg"}
                    ],
                    "crew": [
                      {"id": 500, "name": "Dave Porter", "jobs": [{"job": "Original Music Composer"}]}
                    ]
                  },
                  "networks": [
                    {"id": 174, "name": "AMC", "logo_path": "/amc.png"}
                  ],
                  "keywords": {
                    "results": [
                      {"id": 41525, "name": "Drug Lord"}
                    ]
                  }
                }
                """;

        JsonNode root = OBJECT_MAPPER.readTree(json);
        CatalogEnrichment enrichment = TmdbPayloadExtractor.extractTvEnrichment(root, FIXED_NOW);
        String rating = TmdbPayloadExtractor.extractTvUsRating(root);

        assertThat(rating).isEqualTo("TV-MA");
        assertThat(enrichment.numberOfSeasons()).isEqualTo(5);
        assertThat(enrichment.numberOfEpisodes()).isEqualTo(62);
        assertThat(enrichment.seriesStatus()).isEqualTo("Ended");
        assertThat(enrichment.credits())
                .extracting(CatalogEnrichment.CreditEntry::role)
                .containsExactlyInAnyOrder(
                        CreditRole.CREATOR,
                        CreditRole.ACTOR,
                        CreditRole.ORIGINAL_MUSIC_COMPOSER
                );
        assertThat(enrichment.studios())
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.kind()).isEqualTo(StudioKind.NETWORK);
                    assertThat(s.name()).isEqualTo("AMC");
                });
        assertThat(enrichment.tags())
                .singleElement()
                .satisfies(t -> assertThat(t.slug()).isEqualTo("drug-lord"));
    }
}
