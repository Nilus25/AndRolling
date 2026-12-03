package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.CatalogEnrichment.CollectionRef;
import com.imdbselector.domain.model.CatalogEnrichment.CreditEntry;
import com.imdbselector.domain.model.CatalogEnrichment.RegionWatchAvailability;
import com.imdbselector.domain.model.CatalogEnrichment.StudioEntry;
import com.imdbselector.domain.model.CatalogEnrichment.SystemTagSeed;
import com.imdbselector.domain.model.CatalogEnrichment.WatchProviderEntry;
import com.imdbselector.domain.valueobject.CreditRole;
import com.imdbselector.domain.valueobject.MonetizationType;
import com.imdbselector.domain.valueobject.StudioKind;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class TmdbPayloadExtractor {
    static final int MAX_CAST_COUNT = 8;
    static final int MAX_KEYWORDS_COUNT = 15;
    static final long CACHE_TTL_DAYS = 180L;
    private static final Pattern NON_SLUG_CHARS = Pattern.compile("[^a-z0-9]+");

    private TmdbPayloadExtractor() {
    }

    static CatalogEnrichment extractMovieEnrichment(JsonNode node, Instant now) {
        return extractMovieEnrichment(node, now, Set.of());
    }

    static CatalogEnrichment extractMovieEnrichment(JsonNode node, Instant now, Set<String> allowedRegions) {
        Instant expiresAt = now.plus(CACHE_TTL_DAYS, ChronoUnit.DAYS);
        CollectionRef collection = extractCollectionRef(node.path("belongs_to_collection"));
        List<CreditEntry> credits = extractMovieCredits(node.path("credits"));
        List<StudioEntry> studios = extractStudios(node.path("production_companies"), null);
        List<RegionWatchAvailability> watchRegions = extractWatchRegions(
                node.path("watch/providers").path("results"),
                now,
                expiresAt,
                allowedRegions
        );
        List<SystemTagSeed> tags = extractKeywords(node.path("keywords").path("keywords"));
        return buildEnrichment(
                node,
                null,
                null,
                null,
                collection,
                credits,
                studios,
                watchRegions,
                tags,
                now,
                expiresAt
        );
    }

    static CatalogEnrichment extractTvEnrichment(JsonNode node, Instant now) {
        return extractTvEnrichment(node, now, Set.of());
    }

    static CatalogEnrichment extractTvEnrichment(JsonNode node, Instant now, Set<String> allowedRegions) {
        Instant expiresAt = now.plus(CACHE_TTL_DAYS, ChronoUnit.DAYS);
        Integer seasons = parseNonNegativeIntOrNull(node, "number_of_seasons");
        Integer episodes = parseNonNegativeIntOrNull(node, "number_of_episodes");
        String status = textOrNull(node, "status");
        List<CreditEntry> credits = extractTvCredits(node.path("created_by"), node.path("aggregate_credits"));
        List<StudioEntry> studios = extractStudios(node.path("production_companies"), node.path("networks"));
        List<RegionWatchAvailability> watchRegions = extractWatchRegions(
                node.path("watch/providers").path("results"),
                now,
                expiresAt,
                allowedRegions
        );
        List<SystemTagSeed> tags = extractKeywords(node.path("keywords").path("results"));
        return buildEnrichment(
                node,
                seasons,
                episodes,
                status,
                null,
                credits,
                studios,
                watchRegions,
                tags,
                now,
                expiresAt
        );
    }

    static String extractMovieUsCertification(JsonNode node) {
        JsonNode results = node.path("release_dates").path("results");
        if (!results.isArray()) {
            return null;
        }
        for (JsonNode country : results) {
            if (!"US".equalsIgnoreCase(textOrNull(country, "iso_3166_1"))) {
                continue;
            }
            JsonNode releaseDates = country.path("release_dates");
            if (!releaseDates.isArray()) {
                continue;
            }
            for (JsonNode entry : releaseDates) {
                String cert = textOrNull(entry, "certification");
                if (cert != null) {
                    return cert;
                }
            }
        }
        return null;
    }

    static String extractTvUsRating(JsonNode node) {
        JsonNode results = node.path("content_ratings").path("results");
        if (!results.isArray()) {
            return null;
        }
        for (JsonNode entry : results) {
            if ("US".equalsIgnoreCase(textOrNull(entry, "iso_3166_1"))) {
                String rating = textOrNull(entry, "rating");
                if (rating != null) {
                    return rating;
                }
            }
        }
        return null;
    }

    private static CatalogEnrichment buildEnrichment(
            JsonNode node,
            Integer seasons,
            Integer episodes,
            String status,
            CollectionRef collection,
            List<CreditEntry> credits,
            List<StudioEntry> studios,
            List<RegionWatchAvailability> watchRegions,
            List<SystemTagSeed> tags,
            Instant now,
            Instant expiresAt
    ) {
        return new CatalogEnrichment(
                textOrNull(node, "backdrop_path"),
                textOrNull(node, "tagline"),
                extractYoutubeTrailerKey(node.path("videos").path("results")),
                parsePopularity(node.path("popularity")),
                seasons,
                episodes,
                status,
                null,
                collection,
                credits,
                studios,
                watchRegions,
                tags,
                now,
                expiresAt
        );
    }

    private static CollectionRef extractCollectionRef(JsonNode collectionNode) {
        if (collectionNode == null || collectionNode.isMissingNode() || collectionNode.isNull()) {
            return null;
        }
        long id = collectionNode.path("id").asLong(0);
        String name = textOrNull(collectionNode, "name");
        if (id <= 0 || name == null) {
            return null;
        }
        return new CollectionRef(id, name, textOrNull(collectionNode, "poster_path"), null, null);
    }

    private static List<CreditEntry> extractMovieCredits(JsonNode creditsNode) {
        Map<CreditKey, CreditEntry> collected = new LinkedHashMap<>();
        addTopCast(creditsNode.path("cast"), collected);
        JsonNode crew = creditsNode.path("crew");
        if (crew.isArray()) {
            for (JsonNode member : crew) {
                CreditRole role = mapCrewJob(textOrNull(member, "job"));
                if (role != null) {
                    addCreditIfValid(member, role, null, collected);
                }
            }
        }
        return List.copyOf(collected.values());
    }

    private static List<CreditEntry> extractTvCredits(JsonNode createdBy, JsonNode aggregateCredits) {
        Map<CreditKey, CreditEntry> collected = new LinkedHashMap<>();
        if (createdBy.isArray()) {
            for (JsonNode creator : createdBy) {
                addCreditIfValid(creator, CreditRole.CREATOR, null, collected);
            }
        }
        addTopCast(aggregateCredits.path("cast"), collected);
        JsonNode crew = aggregateCredits.path("crew");
        if (crew.isArray()) {
            for (JsonNode member : crew) {
                JsonNode jobs = member.path("jobs");
                if (jobs.isArray()) {
                    for (JsonNode jobEntry : jobs) {
                        CreditRole role = mapCrewJob(textOrNull(jobEntry, "job"));
                        if (role != null) {
                            addCreditIfValid(member, role, null, collected);
                        }
                    }
                }
            }
        }
        return List.copyOf(collected.values());
    }

    private static void addTopCast(JsonNode castNode, Map<CreditKey, CreditEntry> collected) {
        if (!castNode.isArray()) {
            return;
        }
        short order = 0;
        for (JsonNode actor : castNode) {
            if (order >= MAX_CAST_COUNT) {
                break;
            }
            if (addCreditIfValid(actor, CreditRole.ACTOR, order, collected)) {
                order++;
            }
        }
    }

    private static boolean addCreditIfValid(
            JsonNode personNode,
            CreditRole role,
            Short billingOrder,
            Map<CreditKey, CreditEntry> collected
    ) {
        long personId = personNode.path("id").asLong(0);
        String name = textOrNull(personNode, "name");
        if (personId <= 0 || name == null) {
            return false;
        }
        CreditKey key = new CreditKey(personId, role);
        if (collected.containsKey(key)) {
            return false;
        }
        collected.put(key, new CreditEntry(
                personId,
                name,
                textOrNull(personNode, "profile_path"),
                role,
                billingOrder
        ));
        return true;
    }

    private static CreditRole mapCrewJob(String job) {
        if (job == null) {
            return null;
        }
        return switch (job.trim().toLowerCase(Locale.ROOT)) {
            case "director" -> CreditRole.DIRECTOR;
            case "director of photography" -> CreditRole.DIRECTOR_OF_PHOTOGRAPHY;
            case "original music composer" -> CreditRole.ORIGINAL_MUSIC_COMPOSER;
            case "screenplay", "writer", "story" -> CreditRole.WRITER;
            default -> null;
        };
    }

    private static List<StudioEntry> extractStudios(JsonNode productionCompanies, JsonNode networks) {
        Map<StudioKey, StudioEntry> collected = new LinkedHashMap<>();
        addStudiosFromArray(productionCompanies, StudioKind.PRODUCTION, collected);
        addStudiosFromArray(networks, StudioKind.NETWORK, collected);
        return List.copyOf(collected.values());
    }

    private static void addStudiosFromArray(
            JsonNode arrayNode,
            StudioKind kind,
            Map<StudioKey, StudioEntry> collected
    ) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return;
        }
        for (JsonNode company : arrayNode) {
            long id = company.path("id").asLong(0);
            String name = textOrNull(company, "name");
            if (id <= 0 || name == null) {
                continue;
            }
            StudioKey key = new StudioKey(kind, id);
            collected.putIfAbsent(key, new StudioEntry(
                    id,
                    kind,
                    name,
                    textOrNull(company, "logo_path")
            ));
        }
    }

    private static List<RegionWatchAvailability> extractWatchRegions(
            JsonNode resultsNode,
            Instant fetchedAt,
            Instant expiresAt,
            Set<String> allowedRegions
    ) {
        if (resultsNode == null || !resultsNode.isObject()) {
            return List.of();
        }
        boolean filterRegions = allowedRegions != null && !allowedRegions.isEmpty();
        List<RegionWatchAvailability> regions = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> fields = resultsNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String regionCode = entry.getKey() == null ? "" : entry.getKey().trim().toUpperCase(Locale.ROOT);
            if (regionCode.length() != 2) {
                continue;
            }
            if (filterRegions && !allowedRegions.contains(regionCode)) {
                continue;
            }
            JsonNode regionNode = entry.getValue();
            List<WatchProviderEntry> providers = extractFlatrateProviders(regionNode.path("flatrate"));
            String justwatchLink = textOrNull(regionNode, "link");
            if (providers.isEmpty() && justwatchLink == null) {
                continue;
            }
            regions.add(new RegionWatchAvailability(
                    regionCode,
                    justwatchLink,
                    providers,
                    fetchedAt,
                    expiresAt
            ));
        }
        return List.copyOf(regions);
    }

    private static List<WatchProviderEntry> extractFlatrateProviders(JsonNode flatrateNode) {
        if (flatrateNode == null || !flatrateNode.isArray()) {
            return List.of();
        }
        Map<Integer, WatchProviderEntry> providers = new LinkedHashMap<>();
        for (JsonNode p : flatrateNode) {
            int id = p.path("provider_id").asInt(0);
            String name = textOrNull(p, "provider_name");
            if (id <= 0 || name == null) {
                continue;
            }
            providers.putIfAbsent(id, new WatchProviderEntry(
                    id,
                    name,
                    textOrNull(p, "logo_path"),
                    MonetizationType.FLATRATE
            ));
        }
        return List.copyOf(providers.values());
    }

    private static List<SystemTagSeed> extractKeywords(JsonNode keywordsArray) {
        if (keywordsArray == null || !keywordsArray.isArray()) {
            return List.of();
        }
        List<SystemTagSeed> tags = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        Set<String> seenSlugs = new HashSet<>();
        for (JsonNode kw : keywordsArray) {
            if (tags.size() >= MAX_KEYWORDS_COUNT) {
                break;
            }
            long id = kw.path("id").asLong(0);
            String name = textOrNull(kw, "name");
            if (id <= 0 || name == null) {
                continue;
            }
            String slug = toSlug(name);
            if (slug == null || !seenIds.add(id) || !seenSlugs.add(slug)) {
                continue;
            }
            String label = CatalogEnrichment.trimToNull(name, CatalogEnrichment.MAX_TAG_LENGTH);
            if (label != null) {
                tags.add(new SystemTagSeed(id, slug, label));
            }
        }
        return List.copyOf(tags);
    }

    private static String toSlug(String rawName) {
        String lower = rawName.trim().toLowerCase(Locale.ROOT);
        String replaced = NON_SLUG_CHARS.matcher(lower).replaceAll("-");
        String stripped = replaced.replaceAll("^-+|-+$", "");
        if (stripped.isEmpty()) {
            return null;
        }
        return stripped.length() <= CatalogEnrichment.MAX_TAG_LENGTH
                ? stripped
                : stripped.substring(0, CatalogEnrichment.MAX_TAG_LENGTH);
    }

    private static String extractYoutubeTrailerKey(JsonNode videosArray) {
        if (videosArray == null || !videosArray.isArray()) {
            return null;
        }
        String fallbackKey = null;
        for (JsonNode video : videosArray) {
            if (!"YouTube".equalsIgnoreCase(textOrNull(video, "site"))) {
                continue;
            }
            if (!"Trailer".equalsIgnoreCase(textOrNull(video, "type"))) {
                continue;
            }
            String key = textOrNull(video, "key");
            if (key == null) {
                continue;
            }
            if (video.path("official").asBoolean(false)) {
                return key;
            }
            if (fallbackKey == null) {
                fallbackKey = key;
            }
        }
        return fallbackKey;
    }

    private static BigDecimal parsePopularity(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        double raw = node.asDouble(-1.0);
        if (raw < 0.0) {
            return null;
        }
        return BigDecimal.valueOf(raw).setScale(3, RoundingMode.HALF_UP);
    }

    private static Integer parseNonNegativeIntOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        int val = node.path(field).asInt(-1);
        return val >= 0 ? val : null;
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String value = node.path(field).asText("").trim();
        return value.isEmpty() ? null : value;
    }

    private record CreditKey(long personId, CreditRole role) {
    }

    private record StudioKey(StudioKind kind, long companyId) {
    }
}
