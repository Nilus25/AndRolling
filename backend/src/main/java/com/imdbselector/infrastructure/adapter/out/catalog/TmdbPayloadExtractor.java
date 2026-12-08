package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.CatalogNoiseFilters;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.CrewJob;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.OfferType;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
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
    static final int MAX_TV_CREW_PER_ROLE = 5;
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
        Franchise franchise = extractFranchise(node.path("belongs_to_collection"), now, expiresAt);
        FranchisePlacement placement = franchise == null
                ? null
                : new FranchisePlacement(franchise.tmdbCollectionId(), null);
        ExtractedCredits credits = extractMovieCredits(node.path("credits"));
        List<Studio> studios = extractStudios(node.path("production_companies"), null);
        List<RegionalAvailability> availability = extractWatchRegions(
                node.path("watch/providers").path("results"),
                now,
                expiresAt,
                allowedRegions
        );
        List<Tag> systemTags = extractKeywords(node.path("keywords").path("keywords"));
        return buildEnrichment(
                node,
                null,
                franchise,
                placement,
                credits,
                studios,
                availability,
                systemTags,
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
        SeriesRun seriesRun = SeriesRun.ofNullable(seasons, episodes, status);
        ExtractedCredits credits = extractTvCredits(node.path("created_by"), node.path("aggregate_credits"));
        List<Studio> studios = extractStudios(node.path("production_companies"), node.path("networks"));
        List<RegionalAvailability> availability = extractWatchRegions(
                node.path("watch/providers").path("results"),
                now,
                expiresAt,
                allowedRegions
        );
        List<Tag> systemTags = extractKeywords(node.path("keywords").path("results"));
        return buildEnrichment(
                node,
                seriesRun,
                null,
                null,
                credits,
                studios,
                availability,
                systemTags,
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
            SeriesRun seriesRun,
            Franchise franchise,
            FranchisePlacement placement,
            ExtractedCredits credits,
            List<Studio> studios,
            List<RegionalAvailability> availability,
            List<Tag> systemTags,
            Instant now,
            Instant expiresAt
    ) {
        return new CatalogEnrichment(
                textOrNull(node, "backdrop_path"),
                textOrNull(node, "tagline"),
                YoutubeTrailerKey.ofNullable(extractYoutubeTrailerKey(node.path("videos").path("results"))),
                parsePopularity(node.path("popularity")),
                seriesRun,
                null,
                franchise,
                placement,
                credits.cast(),
                credits.crew(),
                studios,
                availability,
                systemTags,
                now,
                expiresAt
        );
    }

    private static Franchise extractFranchise(JsonNode collectionNode, Instant fetchedAt, Instant expiresAt) {
        if (collectionNode == null || collectionNode.isMissingNode() || collectionNode.isNull()) {
            return null;
        }
        long id = collectionNode.path("id").asLong(0);
        String name = textOrNull(collectionNode, "name");
        if (id <= 0 || name == null) {
            return null;
        }
        return new Franchise(id, name, textOrNull(collectionNode, "poster_path"), null, fetchedAt, expiresAt);
    }

    private static ExtractedCredits extractMovieCredits(JsonNode creditsNode) {
        Map<Long, CastMember> cast = new LinkedHashMap<>();
        Map<CrewKey, CrewMember> crew = new LinkedHashMap<>();
        addTopCast(creditsNode.path("cast"), cast);
        JsonNode crewNode = creditsNode.path("crew");
        if (crewNode.isArray()) {
            for (JsonNode member : crewNode) {
                CrewJob job = mapCrewJob(textOrNull(member, "job"));
                if (job != null) {
                    addCrewIfValid(member, job, crew);
                }
            }
        }
        return new ExtractedCredits(List.copyOf(cast.values()), List.copyOf(crew.values()));
    }

    private static ExtractedCredits extractTvCredits(JsonNode createdBy, JsonNode aggregateCredits) {
        Map<Long, CastMember> cast = new LinkedHashMap<>();
        Map<CrewKey, CrewMember> crew = new LinkedHashMap<>();
        if (createdBy.isArray()) {
            for (JsonNode creator : createdBy) {
                addCrewIfValid(creator, CrewJob.CREATOR, crew);
            }
        }
        addTopCast(aggregateCredits.path("cast"), cast);
        JsonNode crewNode = aggregateCredits.path("crew");
        if (crewNode.isArray()) {
            Map<CrewJob, Map<Long, TvCrewCandidate>> candidatesByJob = new EnumMap<>(CrewJob.class);
            int orderIndex = 0;
            for (JsonNode member : crewNode) {
                Person person = extractPerson(member);
                if (person == null) {
                    continue;
                }
                JsonNode jobs = member.path("jobs");
                if (!jobs.isArray()) {
                    continue;
                }
                for (JsonNode jobEntry : jobs) {
                    CrewJob job = mapCrewJob(textOrNull(jobEntry, "job"));
                    if (job == null) {
                        continue;
                    }
                    int episodes = Math.max(0, jobEntry.path("episode_count").asInt(0));
                    Map<Long, TvCrewCandidate> byPerson =
                            candidatesByJob.computeIfAbsent(job, ignored -> new LinkedHashMap<>());
                    TvCrewCandidate existing = byPerson.get(person.tmdbPersonId());
                    if (existing == null) {
                        byPerson.put(person.tmdbPersonId(), new TvCrewCandidate(person, episodes, orderIndex));
                        orderIndex++;
                    } else {
                        byPerson.put(
                                person.tmdbPersonId(),
                                new TvCrewCandidate(existing.person(), existing.episodeCount() + episodes, existing.orderIndex())
                        );
                    }
                }
            }
            Comparator<TvCrewCandidate> byEpisodesThenOrder = Comparator
                    .comparingInt(TvCrewCandidate::episodeCount).reversed()
                    .thenComparingInt(TvCrewCandidate::orderIndex);
            for (Map.Entry<CrewJob, Map<Long, TvCrewCandidate>> entry : candidatesByJob.entrySet()) {
                CrewJob job = entry.getKey();
                List<TvCrewCandidate> sorted = new ArrayList<>(entry.getValue().values());
                sorted.sort(byEpisodesThenOrder);
                int limit = Math.min(sorted.size(), MAX_TV_CREW_PER_ROLE);
                for (int i = 0; i < limit; i++) {
                    Person person = sorted.get(i).person();
                    CrewKey key = new CrewKey(person.tmdbPersonId(), job);
                    crew.putIfAbsent(key, new CrewMember(person, job));
                }
            }
        }
        return new ExtractedCredits(List.copyOf(cast.values()), List.copyOf(crew.values()));
    }

    private record TvCrewCandidate(Person person, int episodeCount, int orderIndex) {
    }

    private static void addTopCast(JsonNode castNode, Map<Long, CastMember> collected) {
        if (!castNode.isArray()) {
            return;
        }
        short order = 0;
        for (JsonNode actor : castNode) {
            if (order >= MAX_CAST_COUNT) {
                break;
            }
            Person person = extractPerson(actor);
            if (person != null && !collected.containsKey(person.tmdbPersonId())) {
                collected.put(person.tmdbPersonId(), new CastMember(person, order));
                order++;
            }
        }
    }

    private static void addCrewIfValid(
            JsonNode personNode,
            CrewJob job,
            Map<CrewKey, CrewMember> collected
    ) {
        Person person = extractPerson(personNode);
        if (person == null) {
            return;
        }
        CrewKey key = new CrewKey(person.tmdbPersonId(), job);
        collected.putIfAbsent(key, new CrewMember(person, job));
    }

    private static Person extractPerson(JsonNode personNode) {
        long personId = personNode.path("id").asLong(0);
        String name = textOrNull(personNode, "name");
        if (personId <= 0 || name == null) {
            return null;
        }
        return Person.discovered(personId, name, textOrNull(personNode, "profile_path"));
    }

    private static CrewJob mapCrewJob(String job) {
        if (job == null) {
            return null;
        }
        return switch (job.trim().toLowerCase(Locale.ROOT)) {
            case "director" -> CrewJob.DIRECTOR;
            case "director of photography" -> CrewJob.DIRECTOR_OF_PHOTOGRAPHY;
            case "original music composer" -> CrewJob.ORIGINAL_MUSIC_COMPOSER;
            case "screenplay", "writer", "story" -> CrewJob.WRITER;
            default -> null;
        };
    }

    private static List<Studio> extractStudios(JsonNode productionCompanies, JsonNode networks) {
        Map<StudioKey, Studio> collected = new LinkedHashMap<>();
        addStudiosFromArray(productionCompanies, StudioKind.PRODUCTION, collected);
        addStudiosFromArray(networks, StudioKind.NETWORK, collected);
        return List.copyOf(collected.values());
    }

    private static void addStudiosFromArray(
            JsonNode arrayNode,
            StudioKind kind,
            Map<StudioKey, Studio> collected
    ) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return;
        }
        for (JsonNode company : arrayNode) {
            long id = company.path("id").asLong(0);
            String name = textOrNull(company, "name");
            if (id <= 0 || name == null || CatalogNoiseFilters.isIgnoredStudioName(name)) {
                continue;
            }
            StudioKey key = new StudioKey(kind, id);
            collected.putIfAbsent(key, Studio.discovered(
                    id,
                    kind,
                    name,
                    textOrNull(company, "logo_path")
            ));
        }
    }

    private static List<RegionalAvailability> extractWatchRegions(
            JsonNode resultsNode,
            Instant fetchedAt,
            Instant expiresAt,
            Set<String> allowedRegions
    ) {
        if (resultsNode == null || !resultsNode.isObject()) {
            return List.of();
        }
        boolean filterRegions = allowedRegions != null && !allowedRegions.isEmpty();
        List<RegionalAvailability> regions = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> fields = resultsNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String rawCode = entry.getKey() == null ? "" : entry.getKey().trim().toUpperCase(Locale.ROOT);
            if (!RegionCode.isValid(rawCode)) {
                continue;
            }
            if (filterRegions && !allowedRegions.contains(rawCode)) {
                continue;
            }
            JsonNode regionNode = entry.getValue();
            List<StreamingOffer> offers = extractFlatrateOffers(regionNode.path("flatrate"));
            String justWatchLink = textOrNull(regionNode, "link");
            if (offers.isEmpty() && justWatchLink == null) {
                continue;
            }
            regions.add(new RegionalAvailability(
                    RegionCode.of(rawCode),
                    justWatchLink,
                    offers,
                    fetchedAt,
                    expiresAt
            ));
        }
        return List.copyOf(regions);
    }

    private static List<StreamingOffer> extractFlatrateOffers(JsonNode flatrateNode) {
        if (flatrateNode == null || !flatrateNode.isArray()) {
            return List.of();
        }
        Map<Integer, StreamingOffer> offers = new LinkedHashMap<>();
        for (JsonNode p : flatrateNode) {
            int id = p.path("provider_id").asInt(0);
            String name = textOrNull(p, "provider_name");
            if (id <= 0 || name == null || CatalogNoiseFilters.isIgnoredStudioName(name)) {
                continue;
            }
            offers.putIfAbsent(id, new StreamingOffer(
                    new StreamingService(id, name, textOrNull(p, "logo_path")),
                    OfferType.SUBSCRIPTION
            ));
        }
        return List.copyOf(offers.values());
    }

    private static List<Tag> extractKeywords(JsonNode keywordsArray) {
        if (keywordsArray == null || !keywordsArray.isArray()) {
            return List.of();
        }
        List<Tag> tags = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        Set<String> seenSlugs = new HashSet<>();
        for (JsonNode kw : keywordsArray) {
            if (tags.size() >= MAX_KEYWORDS_COUNT) {
                break;
            }
            long id = kw.path("id").asLong(0);
            String name = textOrNull(kw, "name");
            if (id <= 0 || name == null || CatalogNoiseFilters.isIgnoredStudioName(name)) {
                continue;
            }
            String slug = toSlug(name);
            if (slug == null || !seenIds.add(id) || !seenSlugs.add(slug)) {
                continue;
            }
            String label = CatalogText.trimToNull(name, Tag.MAX_LABEL_LENGTH);
            if (label != null) {
                tags.add(Tag.systemSeed(id, TagSlug.of(slug), label));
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
        return stripped.length() <= TagSlug.MAX_LENGTH
                ? stripped
                : stripped.substring(0, TagSlug.MAX_LENGTH);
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

    private record ExtractedCredits(List<CastMember> cast, List<CrewMember> crew) {
    }

    private record CrewKey(long personId, CrewJob job) {
    }

    private record StudioKey(StudioKind kind, long companyId) {
    }
}
