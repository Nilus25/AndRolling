package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.domain.valueobject.FeaturedWatchProviderRule;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MonetizationType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchProviderOption;
import com.imdbselector.infrastructure.jooq.tables.MediaItems;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Record1;
import org.jooq.Result;
import org.jooq.impl.DSL;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_PROVIDERS;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
import static com.imdbselector.infrastructure.jooq.Tables.WATCH_PROVIDERS;

public final class JooqMediaFilterLookupAdapter implements MediaFilterLookupPort {
    private static final int BATCH_SIZE = 500;

    private final DSLContext dsl;

    public JooqMediaFilterLookupAdapter(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Map<MediaId, MediaFilterSignals> loadSignals(
            Set<MediaId> mediaIds,
            UserId actorId,
            RegionCode region,
            Set<SignalFacet> facets,
            Set<UserSubscription> subscriptions
    ) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return Map.of();
        }
        Set<SignalFacet> effectiveFacets = facets == null ? Set.of() : facets;
        boolean includePeople = effectiveFacets.contains(SignalFacet.PEOPLE);
        boolean includeStudios = effectiveFacets.contains(SignalFacet.STUDIOS);
        boolean includeTags = effectiveFacets.contains(SignalFacet.TAGS);
        boolean includeProviderNames = effectiveFacets.contains(SignalFacet.PROVIDER_NAMES);
        boolean includeSubscriptionOffers = effectiveFacets.contains(SignalFacet.SUBSCRIPTION_OFFERS)
                && subscriptions != null
                && !subscriptions.isEmpty();
        boolean includePreviousPartSeen = effectiveFacets.contains(SignalFacet.PREVIOUS_PART_SEEN)
                && actorId != null;
        if (!includePeople && !includeStudios && !includeTags && !includeProviderNames
                && !includeSubscriptionOffers && !includePreviousPartSeen) {
            return Map.of();
        }

        Map<MediaId, SignalAccumulator> accumulators = new HashMap<>();
        List<UUID> rawIds = mediaIds.stream().map(MediaId::value).toList();

        for (int start = 0; start < rawIds.size(); start += BATCH_SIZE) {
            List<UUID> chunk = rawIds.subList(start, Math.min(start + BATCH_SIZE, rawIds.size()));
            if (includePeople) {
                loadPeopleChunk(chunk, accumulators);
            }
            if (includeStudios) {
                loadStudiosChunk(chunk, accumulators);
            }
            if (includeTags) {
                loadTagsChunk(chunk, accumulators);
            }
            if (includeProviderNames || includeSubscriptionOffers) {
                loadProvidersChunk(chunk, region, includeProviderNames, subscriptions, accumulators);
            }
            if (includePreviousPartSeen) {
                loadPreviousPartSeenChunk(chunk, actorId, accumulators);
            }
        }

        Map<MediaId, MediaFilterSignals> result = new HashMap<>(accumulators.size());
        for (Map.Entry<MediaId, SignalAccumulator> entry : accumulators.entrySet()) {
            result.put(entry.getKey(), entry.getValue().build());
        }
        return result;
    }

    private void loadPreviousPartSeenChunk(
            List<UUID> chunk,
            UserId actorId,
            Map<MediaId, SignalAccumulator> accumulators
    ) {
        MediaItems curItem = MEDIA_ITEMS.as("cur_media");
        MediaItems prevItem = MEDIA_ITEMS.as("prev_media");
        List<UUID> matchedIds = dsl.selectDistinct(curItem.ID)
                .from(curItem)
                .join(prevItem).on(
                        prevItem.TMDB_COLLECTION_ID.eq(curItem.TMDB_COLLECTION_ID)
                                .and(prevItem.COLLECTION_POSITION.eq(curItem.COLLECTION_POSITION.minus(1))))
                .join(USER_SEEN_MEDIA).on(
                        USER_SEEN_MEDIA.MEDIA_ID.eq(prevItem.ID)
                                .and(USER_SEEN_MEDIA.USER_ID.eq(actorId.value()))
                                .and(USER_SEEN_MEDIA.STATUS.eq(ProgressStatus.SEEN.name())))
                .where(curItem.ID.in(chunk))
                .and(curItem.TMDB_COLLECTION_ID.isNotNull())
                .and(curItem.TMDB_COLLECTION_ID.gt(0L))
                .and(curItem.COLLECTION_POSITION.isNotNull())
                .and(curItem.COLLECTION_POSITION.gt(1))
                .fetch(Record1::value1);
        for (UUID id : matchedIds) {
            accumulators.computeIfAbsent(new MediaId(id), ignored -> new SignalAccumulator()).previousPartSeen = true;
        }
    }

    private void loadPeopleChunk(List<UUID> chunk, Map<MediaId, SignalAccumulator> accumulators) {
        Result<? extends Record> rows = dsl
                .select(MEDIA_CREDITS.MEDIA_ID, PEOPLE.NAME, MEDIA_CREDITS.ROLE)
                .from(MEDIA_CREDITS)
                .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                .where(MEDIA_CREDITS.MEDIA_ID.in(chunk))
                .fetch();
        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(MEDIA_CREDITS.MEDIA_ID));
            String name = row.get(PEOPLE.NAME);
            String role = row.get(MEDIA_CREDITS.ROLE);
            if (name == null || name.isBlank()) {
                continue;
            }
            String lowerName = name.trim().toLowerCase(Locale.ROOT);
            SignalAccumulator acc = accumulators.computeIfAbsent(mediaId, ignored -> new SignalAccumulator());
            acc.creditedPeople.add(lowerName);
            if (role == null) {
                continue;
            }
            String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
            if (MediaCreditRoles.DIRECTOR_ROLES.contains(normalizedRole)) {
                acc.directors.add(lowerName);
            } else if (MediaCreditRoles.ACTOR_ROLES.contains(normalizedRole)) {
                acc.actors.add(lowerName);
            } else if (MediaCreditRoles.WRITER_ROLES.contains(normalizedRole)) {
                acc.writers.add(lowerName);
            } else if (MediaCreditRoles.COMPOSER_ROLES.contains(normalizedRole)) {
                acc.composers.add(lowerName);
            } else if (MediaCreditRoles.CINEMATOGRAPHER_ROLES.contains(normalizedRole)) {
                acc.cinematographers.add(lowerName);
            } else if (MediaCreditRoles.CREATOR_ROLES.contains(normalizedRole)) {
                acc.creators.add(lowerName);
            }
        }
    }

    private void loadStudiosChunk(List<UUID> chunk, Map<MediaId, SignalAccumulator> accumulators) {
        Result<? extends Record> rows = dsl
                .select(MEDIA_STUDIOS.MEDIA_ID, STUDIOS.NAME)
                .from(MEDIA_STUDIOS)
                .join(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                .where(MEDIA_STUDIOS.MEDIA_ID.in(chunk))
                .fetch();
        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(MEDIA_STUDIOS.MEDIA_ID));
            String name = row.get(STUDIOS.NAME);
            if (name != null && !name.isBlank()) {
                accumulators.computeIfAbsent(mediaId, ignored -> new SignalAccumulator())
                        .studios.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void loadTagsChunk(List<UUID> chunk, Map<MediaId, SignalAccumulator> accumulators) {
        Result<? extends Record> rows = dsl
                .select(TITLE_TAGS.MEDIA_ID, TAGS.LABEL, TAGS.SLUG)
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .where(TITLE_TAGS.MEDIA_ID.in(chunk))
                .and(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.ge(0))
                .fetch();
        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(TITLE_TAGS.MEDIA_ID));
            String label = row.get(TAGS.LABEL);
            String slug = row.get(TAGS.SLUG);
            SignalAccumulator acc = accumulators.computeIfAbsent(mediaId, ignored -> new SignalAccumulator());
            if (label != null && !label.isBlank()) {
                acc.tags.add(label.trim().toLowerCase(Locale.ROOT));
            }
            if (slug != null && !slug.isBlank()) {
                acc.tags.add(slug.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void loadProvidersChunk(
            List<UUID> chunk,
            RegionCode region,
            boolean includeProviderNames,
            Set<UserSubscription> subscriptions,
            Map<MediaId, SignalAccumulator> accumulators
    ) {
        boolean collectOffers = subscriptions != null && !subscriptions.isEmpty();
        Condition condition = MEDIA_WATCH_PROVIDERS.MEDIA_ID.in(chunk);
        Condition subscriptionCondition = collectOffers ? buildSubscriptionCondition(subscriptions) : DSL.falseCondition();
        if (includeProviderNames && region != null && collectOffers) {
            condition = condition.and(MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(region.value()).or(subscriptionCondition));
        } else if (includeProviderNames && region != null) {
            condition = condition.and(MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(region.value()));
        } else if (collectOffers) {
            condition = condition.and(subscriptionCondition);
        }
        Result<? extends Record> rows = dsl
                .select(
                        MEDIA_WATCH_PROVIDERS.MEDIA_ID,
                        MEDIA_WATCH_PROVIDERS.REGION_CODE,
                        WATCH_PROVIDERS.TMDB_PROVIDER_ID,
                        WATCH_PROVIDERS.NAME,
                        WATCH_PROVIDERS.LOGO_PATH,
                        MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE
                )
                .from(MEDIA_WATCH_PROVIDERS)
                .join(WATCH_PROVIDERS)
                .on(WATCH_PROVIDERS.TMDB_PROVIDER_ID.eq(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID))
                .where(condition)
                .orderBy(WATCH_PROVIDERS.NAME.asc(), MEDIA_WATCH_PROVIDERS.REGION_CODE.asc())
                .fetch();

        for (Record row : rows) {
            MediaId mediaId = new MediaId(row.get(MEDIA_WATCH_PROVIDERS.MEDIA_ID));
            String rowRegionRaw = row.get(MEDIA_WATCH_PROVIDERS.REGION_CODE);
            Integer providerId = row.get(WATCH_PROVIDERS.TMDB_PROVIDER_ID);
            String providerName = row.get(WATCH_PROVIDERS.NAME);
            String logoPath = row.get(WATCH_PROVIDERS.LOGO_PATH);
            String rawMonetization = row.get(MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE);
            if (providerId == null || providerName == null || providerName.isBlank() || rowRegionRaw == null || rowRegionRaw.isBlank()) {
                continue;
            }
            RegionCode rowRegion = RegionCode.of(rowRegionRaw);
            SignalAccumulator acc = accumulators.computeIfAbsent(mediaId, ignored -> new SignalAccumulator());
            if (includeProviderNames && (region == null || region.equals(rowRegion))) {
                acc.providerNames.add(providerName.trim().toLowerCase(Locale.ROOT));
            }
            if (collectOffers && subscriptions.contains(new UserSubscription(providerId, rowRegion)) && rawMonetization != null) {
                MonetizationType monetizationType = parseMonetization(rawMonetization);
                if (monetizationType != null) {
                    acc.offers.putIfAbsent(
                            providerId + ":" + rowRegion.value() + ":" + monetizationType.name(),
                            new MatchedStreamingOffer(providerId, providerName, logoPath, monetizationType, rowRegion)
                    );
                }
            }
        }
    }

    private static Condition buildSubscriptionCondition(Set<UserSubscription> subscriptions) {
        List<Condition> pairConditions = new ArrayList<>(subscriptions.size());
        for (UserSubscription subscription : subscriptions) {
            pairConditions.add(
                    MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID.eq(subscription.providerId())
                            .and(MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(subscription.regionCode().value()))
            );
        }
        return DSL.or(pairConditions);
    }

    @Override
    public List<WatchProviderOption> listWatchProviders(
            RegionCode optionalRegion,
            List<FeaturedWatchProviderRule> featuredRules
    ) {
        Map<Integer, Set<String>> regionsByProvider = new HashMap<>();
        Result<? extends Record> regionRows = dsl
                .selectDistinct(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID, MEDIA_WATCH_PROVIDERS.REGION_CODE)
                .from(MEDIA_WATCH_PROVIDERS)
                .fetch();
        for (Record row : regionRows) {
            Integer providerId = row.get(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID);
            String regionCode = row.get(MEDIA_WATCH_PROVIDERS.REGION_CODE);
            if (providerId != null && regionCode != null && !regionCode.isBlank()) {
                regionsByProvider
                        .computeIfAbsent(providerId, ignored -> new LinkedHashSet<>())
                        .add(regionCode.trim().toUpperCase(Locale.ROOT));
            }
        }

        Result<? extends Record> providerRows = dsl
                .select(WATCH_PROVIDERS.TMDB_PROVIDER_ID, WATCH_PROVIDERS.NAME, WATCH_PROVIDERS.LOGO_PATH)
                .from(WATCH_PROVIDERS)
                .orderBy(WATCH_PROVIDERS.NAME.asc())
                .fetch();

        Map<String, WatchProviderOption> deduplicatedByName = new LinkedHashMap<>();
        int index = 0;
        for (Record row : providerRows) {
            Integer providerId = row.get(WATCH_PROVIDERS.TMDB_PROVIDER_ID);
            String name = row.get(WATCH_PROVIDERS.NAME);
            if (providerId == null || name == null || name.isBlank()) {
                continue;
            }
            String logoPath = row.get(WATCH_PROVIDERS.LOGO_PATH);
            Set<String> availableRegions = regionsByProvider.getOrDefault(providerId, Set.of());
            boolean featured = isFeatured(name, optionalRegion, featuredRules);
            if (optionalRegion != null && !availableRegions.isEmpty()
                    && !availableRegions.contains(optionalRegion.value())) {
                continue;
            }
            String normalizedKey = name.trim().toLowerCase(Locale.ROOT);
            WatchProviderOption candidate = new WatchProviderOption(
                    providerId,
                    name,
                    logoPath,
                    index++,
                    availableRegions,
                    featured
            );
            WatchProviderOption existing = deduplicatedByName.get(normalizedKey);
            if (existing == null || shouldPreferProvider(candidate, existing, optionalRegion)) {
                deduplicatedByName.put(normalizedKey, candidate);
            }
        }
        return new ArrayList<>(deduplicatedByName.values());
    }

    private static boolean shouldPreferProvider(
            WatchProviderOption candidate,
            WatchProviderOption existing,
            RegionCode optionalRegion
    ) {
        if (optionalRegion != null) {
            boolean candidateInRegion = candidate.availableRegions().contains(optionalRegion.value());
            boolean existingInRegion = existing.availableRegions().contains(optionalRegion.value());
            if (candidateInRegion != existingInRegion) {
                return candidateInRegion;
            }
        }
        if (candidate.availableRegions().size() != existing.availableRegions().size()) {
            return candidate.availableRegions().size() > existing.availableRegions().size();
        }
        return candidate.providerId() < existing.providerId();
    }

    @Override
    public Set<String> listAvailableOriginCountries() {
        List<String> rawValues = dsl.selectDistinct(MEDIA_ITEMS.ORIGIN_COUNTRY)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.ORIGIN_COUNTRY.isNotNull().and(MEDIA_ITEMS.ORIGIN_COUNTRY.ne("")))
                .fetch(MEDIA_ITEMS.ORIGIN_COUNTRY);
        Set<String> codes = new LinkedHashSet<>();
        for (String raw : rawValues) {
            for (String token : raw.split(",")) {
                String normalized = token.trim().toUpperCase(Locale.ROOT);
                if (!normalized.isEmpty()) {
                    codes.add(normalized);
                }
            }
        }
        return codes;
    }

    @Override
    public Set<String> listAvailableOriginalLanguages() {
        List<String> rawValues = dsl.selectDistinct(MEDIA_ITEMS.ORIGINAL_LANGUAGE)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.ORIGINAL_LANGUAGE.isNotNull().and(MEDIA_ITEMS.ORIGINAL_LANGUAGE.ne("")))
                .fetch(MEDIA_ITEMS.ORIGINAL_LANGUAGE);
        Set<String> langs = new LinkedHashSet<>();
        for (String raw : rawValues) {
            String normalized = raw.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isEmpty()) {
                langs.add(normalized);
            }
        }
        return langs;
    }

    @Override
    public Set<String> listAvailableCertifications() {
        List<String> rawValues = dsl.selectDistinct(MEDIA_ITEMS.RATED)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.RATED.isNotNull().and(MEDIA_ITEMS.RATED.ne("")))
                .fetch(MEDIA_ITEMS.RATED);
        Set<String> certs = new LinkedHashSet<>();
        for (String raw : rawValues) {
            String trimmed = raw.trim();
            if (!trimmed.isEmpty() && !"N/A".equalsIgnoreCase(trimmed)) {
                certs.add(trimmed);
            }
        }
        return certs;
    }

    @Override
    public Set<String> listAvailableSeriesStatuses() {
        List<String> rawValues = dsl.selectDistinct(MEDIA_ITEMS.SERIES_STATUS)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.SERIES_STATUS.isNotNull().and(MEDIA_ITEMS.SERIES_STATUS.ne("")))
                .fetch(MEDIA_ITEMS.SERIES_STATUS);
        Set<String> statuses = new LinkedHashSet<>();
        for (String raw : rawValues) {
            String trimmed = raw.trim();
            if (!trimmed.isEmpty()) {
                statuses.add(trimmed);
            }
        }
        return statuses;
    }

    @Override
    public List<String> listPopularCommunityTagLabels(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return dsl.select(TAGS.SLUG)
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .where(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.ge(0))
                .groupBy(TAGS.ID, TAGS.SLUG, TAGS.LABEL)
                .orderBy(
                        DSL.sum(TITLE_TAGS.VOTE_SCORE).desc(),
                        DSL.count(TITLE_TAGS.MEDIA_ID).desc(),
                        TAGS.LABEL.asc()
                )
                .limit(limit)
                .fetch(TAGS.SLUG);
    }

    private static boolean isFeatured(
            String providerName,
            RegionCode optionalRegion,
            List<FeaturedWatchProviderRule> featuredRules
    ) {
        if (featuredRules == null || featuredRules.isEmpty()) {
            return false;
        }
        for (FeaturedWatchProviderRule rule : featuredRules) {
            if (rule.matchesProviderName(providerName)) {
                return optionalRegion == null || rule.appliesToRegion(optionalRegion.value());
            }
        }
        return false;
    }

    private static MonetizationType parseMonetization(String raw) {
        try {
            return MonetizationType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static final class SignalAccumulator {
        final Set<String> creditedPeople = new LinkedHashSet<>();
        final Set<String> directors = new LinkedHashSet<>();
        final Set<String> actors = new LinkedHashSet<>();
        final Set<String> writers = new LinkedHashSet<>();
        final Set<String> composers = new LinkedHashSet<>();
        final Set<String> cinematographers = new LinkedHashSet<>();
        final Set<String> creators = new LinkedHashSet<>();
        final Set<String> studios = new LinkedHashSet<>();
        final Set<String> tags = new LinkedHashSet<>();
        final Set<String> providerNames = new LinkedHashSet<>();
        final Map<String, MatchedStreamingOffer> offers = new LinkedHashMap<>();
        boolean previousPartSeen;

        MediaFilterSignals build() {
            return new MediaFilterSignals(
                    creditedPeople,
                    directors,
                    actors,
                    writers,
                    composers,
                    cinematographers,
                    creators,
                    studios,
                    tags,
                    providerNames,
                    new ArrayList<>(offers.values()),
                    previousPartSeen
            );
        }
    }
}
