package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.CatalogEnrichment.CollectionRef;
import com.imdbselector.domain.model.CatalogEnrichment.CreditEntry;
import com.imdbselector.domain.model.CatalogEnrichment.RegionWatchAvailability;
import com.imdbselector.domain.model.CatalogEnrichment.StudioEntry;
import com.imdbselector.domain.model.CatalogEnrichment.SystemTagSeed;
import com.imdbselector.domain.model.CatalogEnrichment.WatchProviderEntry;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.StudioKind;
import org.jooq.DSLContext;
import org.jooq.Query;
import org.jooq.Record2;
import org.jooq.Record3;
import org.jooq.impl.DSL;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_COLLECTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_PROVIDERS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_REGIONS;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCH_PROVIDERS;

public final class JooqCatalogEnrichmentRepository implements CatalogEnrichmentRepositoryPort {
    private static final long MAX_TTL_DAYS = 180L;

    private final DSLContext dsl;
    private final Clock clock;

    public JooqCatalogEnrichmentRepository(DSLContext dsl, Clock clock) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void saveEnrichment(MediaId mediaId, CatalogEnrichment enrichment) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        if (enrichment == null) {
            return;
        }
        Instant nowInstant = clock.instant();
        OffsetDateTime now = nowInstant.atOffset(ZoneOffset.UTC);
        Instant enrichedAtInstant = enrichment.tmdbEnrichedAt() != null ? enrichment.tmdbEnrichedAt() : nowInstant;
        Instant maxAllowedExpiry = enrichedAtInstant.plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
        Instant expiresAtInstant = enrichment.tmdbExpiresAt() != null && !enrichment.tmdbExpiresAt().isAfter(maxAllowedExpiry)
                ? enrichment.tmdbExpiresAt()
                : maxAllowedExpiry;

        dsl.transaction(configuration -> {
            DSLContext tx = DSL.using(configuration);
            UUID mediaUuid = mediaId.value();

            Long collectionId = null;
            Integer collectionPosition = null;
            if (enrichment.collection() != null) {
                CollectionRef col = enrichment.collection();
                collectionId = col.tmdbCollectionId();
                collectionPosition = col.position();
                tx.insertInto(MEDIA_COLLECTIONS)
                        .set(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID, col.tmdbCollectionId())
                        .set(MEDIA_COLLECTIONS.NAME, col.name())
                        .set(MEDIA_COLLECTIONS.POSTER_PATH, col.posterPath())
                        .set(MEDIA_COLLECTIONS.TOTAL_PARTS, col.totalParts())
                        .set(MEDIA_COLLECTIONS.FETCHED_AT, now)
                        .set(MEDIA_COLLECTIONS.EXPIRES_AT, now.plusDays(MAX_TTL_DAYS))
                        .onConflict(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID)
                        .doUpdate()
                        .set(MEDIA_COLLECTIONS.NAME, col.name())
                        .set(MEDIA_COLLECTIONS.POSTER_PATH, DSL.coalesce(DSL.val(col.posterPath()), MEDIA_COLLECTIONS.POSTER_PATH))
                        .set(MEDIA_COLLECTIONS.TOTAL_PARTS, DSL.coalesce(DSL.val(col.totalParts()), MEDIA_COLLECTIONS.TOTAL_PARTS))
                        .execute();
            }

            tx.update(MEDIA_ITEMS)
                    .set(MEDIA_ITEMS.BACKDROP_PATH, DSL.coalesce(DSL.val(enrichment.backdropPath()), MEDIA_ITEMS.BACKDROP_PATH))
                    .set(MEDIA_ITEMS.TAGLINE, DSL.coalesce(DSL.val(enrichment.tagline()), MEDIA_ITEMS.TAGLINE))
                    .set(MEDIA_ITEMS.TRAILER_YOUTUBE_KEY, DSL.coalesce(DSL.val(enrichment.trailerYoutubeKey()), MEDIA_ITEMS.TRAILER_YOUTUBE_KEY))
                    .set(MEDIA_ITEMS.TMDB_POPULARITY, enrichment.tmdbPopularity())
                    .set(MEDIA_ITEMS.NUMBER_OF_SEASONS, DSL.coalesce(DSL.val(enrichment.numberOfSeasons()), MEDIA_ITEMS.NUMBER_OF_SEASONS))
                    .set(MEDIA_ITEMS.NUMBER_OF_EPISODES, DSL.coalesce(DSL.val(enrichment.numberOfEpisodes()), MEDIA_ITEMS.NUMBER_OF_EPISODES))
                    .set(MEDIA_ITEMS.SERIES_STATUS, DSL.coalesce(DSL.val(enrichment.seriesStatus()), MEDIA_ITEMS.SERIES_STATUS))
                    .set(MEDIA_ITEMS.AWARDS_TEXT, DSL.coalesce(DSL.val(enrichment.awardsText()), MEDIA_ITEMS.AWARDS_TEXT))
                    .set(MEDIA_ITEMS.TMDB_COLLECTION_ID, DSL.coalesce(DSL.val(collectionId), MEDIA_ITEMS.TMDB_COLLECTION_ID))
                    .set(MEDIA_ITEMS.COLLECTION_POSITION, DSL.coalesce(DSL.val(collectionPosition), MEDIA_ITEMS.COLLECTION_POSITION))
                    .set(MEDIA_ITEMS.TMDB_ENRICHED_AT, enrichedAtInstant.atOffset(ZoneOffset.UTC))
                    .set(MEDIA_ITEMS.TMDB_EXPIRES_AT, expiresAtInstant.atOffset(ZoneOffset.UTC))
                    .set(MEDIA_ITEMS.UPDATED_AT, now)
                    .where(MEDIA_ITEMS.ID.eq(mediaUuid))
                    .execute();

            saveCredits(tx, mediaUuid, enrichment.credits());
            saveStudios(tx, mediaUuid, enrichment.studios());
            saveWatchAvailability(tx, mediaUuid, enrichment.watchRegions(), nowInstant);
            saveSystemTags(tx, mediaUuid, enrichment.tags());
        });
    }

    @Override
    public void saveOmdbAwards(MediaId mediaId, String awardsText) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        if (awardsText == null || awardsText.isBlank()) {
            return;
        }
        dsl.update(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.AWARDS_TEXT, awardsText)
                .set(MEDIA_ITEMS.UPDATED_AT, clock.instant().atOffset(ZoneOffset.UTC))
                .where(MEDIA_ITEMS.ID.eq(mediaId.value()))
                .execute();
    }

    @Override
    public Optional<CollectionCacheEntry> findCollection(long tmdbCollectionId) {
        return dsl.select(
                        MEDIA_COLLECTIONS.TMDB_COLLECTION_ID,
                        MEDIA_COLLECTIONS.NAME,
                        MEDIA_COLLECTIONS.POSTER_PATH,
                        MEDIA_COLLECTIONS.TOTAL_PARTS,
                        MEDIA_COLLECTIONS.FETCHED_AT,
                        MEDIA_COLLECTIONS.EXPIRES_AT
                )
                .from(MEDIA_COLLECTIONS)
                .where(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID.eq(tmdbCollectionId))
                .fetchOptional(record -> new CollectionCacheEntry(
                        record.get(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID),
                        record.get(MEDIA_COLLECTIONS.NAME),
                        record.get(MEDIA_COLLECTIONS.POSTER_PATH),
                        record.get(MEDIA_COLLECTIONS.TOTAL_PARTS),
                        record.get(MEDIA_COLLECTIONS.FETCHED_AT).toInstant(),
                        record.get(MEDIA_COLLECTIONS.EXPIRES_AT).toInstant()
                ));
    }

    @Override
    public void saveCollection(CollectionCacheEntry collection) {
        Objects.requireNonNull(collection, "collection must not be null");
        Instant maxExpiry = collection.fetchedAt().plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
        Instant boundedExpiry = collection.expiresAt().isAfter(maxExpiry) ? maxExpiry : collection.expiresAt();
        dsl.insertInto(MEDIA_COLLECTIONS)
                .set(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID, collection.tmdbCollectionId())
                .set(MEDIA_COLLECTIONS.NAME, collection.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, collection.posterPath())
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, collection.totalParts())
                .set(MEDIA_COLLECTIONS.FETCHED_AT, collection.fetchedAt().atOffset(ZoneOffset.UTC))
                .set(MEDIA_COLLECTIONS.EXPIRES_AT, boundedExpiry.atOffset(ZoneOffset.UTC))
                .onConflict(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID)
                .doUpdate()
                .set(MEDIA_COLLECTIONS.NAME, collection.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, collection.posterPath())
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, collection.totalParts())
                .set(MEDIA_COLLECTIONS.FETCHED_AT, collection.fetchedAt().atOffset(ZoneOffset.UTC))
                .set(MEDIA_COLLECTIONS.EXPIRES_AT, boundedExpiry.atOffset(ZoneOffset.UTC))
                .execute();
    }

    private static void saveCredits(DSLContext tx, UUID mediaUuid, List<CreditEntry> credits) {
        if (credits.isEmpty()) {
            return;
        }
        List<Long> personTmdbIds = new ArrayList<>(credits.size());
        List<Query> personUpserts = new ArrayList<>(credits.size());
        for (CreditEntry credit : credits) {
            personTmdbIds.add(credit.tmdbPersonId());
            personUpserts.add(
                    tx.insertInto(PEOPLE)
                            .set(PEOPLE.ID, UUID.randomUUID())
                            .set(PEOPLE.TMDB_PERSON_ID, credit.tmdbPersonId())
                            .set(PEOPLE.NAME, credit.name())
                            .set(PEOPLE.PROFILE_PATH, credit.profilePath())
                            .onConflict(PEOPLE.TMDB_PERSON_ID)
                            .doUpdate()
                            .set(PEOPLE.NAME, credit.name())
                            .set(PEOPLE.PROFILE_PATH, DSL.coalesce(DSL.val(credit.profilePath()), PEOPLE.PROFILE_PATH))
            );
        }
        tx.batch(personUpserts).execute();

        Map<Long, UUID> personIdsByTmdbId = tx.select(PEOPLE.TMDB_PERSON_ID, PEOPLE.ID)
                .from(PEOPLE)
                .where(PEOPLE.TMDB_PERSON_ID.in(personTmdbIds))
                .fetchMap(PEOPLE.TMDB_PERSON_ID, PEOPLE.ID);

        tx.deleteFrom(MEDIA_CREDITS)
                .where(MEDIA_CREDITS.MEDIA_ID.eq(mediaUuid))
                .execute();

        List<Query> creditInserts = new ArrayList<>(credits.size());
        for (CreditEntry credit : credits) {
            UUID personId = personIdsByTmdbId.get(credit.tmdbPersonId());
            if (personId != null) {
                creditInserts.add(
                        tx.insertInto(MEDIA_CREDITS)
                                .set(MEDIA_CREDITS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_CREDITS.PERSON_ID, personId)
                                .set(MEDIA_CREDITS.ROLE, credit.role().name())
                                .set(MEDIA_CREDITS.BILLING_ORDER, credit.billingOrder())
                                .onConflictDoNothing()
                );
            }
        }
        if (!creditInserts.isEmpty()) {
            tx.batch(creditInserts).execute();
        }
    }

    private static void saveStudios(DSLContext tx, UUID mediaUuid, List<StudioEntry> studios) {
        if (studios.isEmpty()) {
            return;
        }
        List<Long> companyIds = new ArrayList<>(studios.size());
        List<Query> studioUpserts = new ArrayList<>(studios.size());
        for (StudioEntry studio : studios) {
            companyIds.add(studio.tmdbCompanyId());
            studioUpserts.add(
                    tx.insertInto(STUDIOS)
                            .set(STUDIOS.ID, UUID.randomUUID())
                            .set(STUDIOS.TMDB_COMPANY_ID, studio.tmdbCompanyId())
                            .set(STUDIOS.KIND, studio.kind().name())
                            .set(STUDIOS.NAME, studio.name())
                            .set(STUDIOS.LOGO_PATH, studio.logoPath())
                            .onConflict(STUDIOS.KIND, STUDIOS.TMDB_COMPANY_ID)
                            .doUpdate()
                            .set(STUDIOS.NAME, studio.name())
                            .set(STUDIOS.LOGO_PATH, DSL.coalesce(DSL.val(studio.logoPath()), STUDIOS.LOGO_PATH))
            );
        }
        tx.batch(studioUpserts).execute();

        Map<StudioKey, UUID> studioIds = new HashMap<>();
        List<Record3<String, Long, UUID>> rows = tx.select(STUDIOS.KIND, STUDIOS.TMDB_COMPANY_ID, STUDIOS.ID)
                .from(STUDIOS)
                .where(STUDIOS.TMDB_COMPANY_ID.in(companyIds))
                .fetch();
        for (Record3<String, Long, UUID> row : rows) {
            studioIds.put(new StudioKey(StudioKind.valueOf(row.value1()), row.value2()), row.value3());
        }

        tx.deleteFrom(MEDIA_STUDIOS)
                .where(MEDIA_STUDIOS.MEDIA_ID.eq(mediaUuid))
                .execute();

        List<Query> linkInserts = new ArrayList<>(studios.size());
        for (StudioEntry studio : studios) {
            UUID studioId = studioIds.get(new StudioKey(studio.kind(), studio.tmdbCompanyId()));
            if (studioId != null) {
                linkInserts.add(
                        tx.insertInto(MEDIA_STUDIOS)
                                .set(MEDIA_STUDIOS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_STUDIOS.STUDIO_ID, studioId)
                                .onConflictDoNothing()
                );
            }
        }
        if (!linkInserts.isEmpty()) {
            tx.batch(linkInserts).execute();
        }
    }

    private static void saveWatchAvailability(
            DSLContext tx,
            UUID mediaUuid,
            List<RegionWatchAvailability> regions,
            Instant nowInstant
    ) {
        if (regions.isEmpty()) {
            return;
        }
        List<Query> providerUpserts = new ArrayList<>();
        List<Query> regionUpserts = new ArrayList<>(regions.size());
        List<Query> mediaProviderInserts = new ArrayList<>();

        for (RegionWatchAvailability region : regions) {
            Instant fetched = region.fetchedAt() != null ? region.fetchedAt() : nowInstant;
            Instant maxExpiry = fetched.plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
            Instant boundedExpiry = region.expiresAt().isAfter(maxExpiry) ? maxExpiry : region.expiresAt();
            OffsetDateTime fetchedOffset = fetched.atOffset(ZoneOffset.UTC);
            OffsetDateTime expiresOffset = boundedExpiry.atOffset(ZoneOffset.UTC);

            regionUpserts.add(
                    tx.insertInto(MEDIA_WATCH_REGIONS)
                            .set(MEDIA_WATCH_REGIONS.MEDIA_ID, mediaUuid)
                            .set(MEDIA_WATCH_REGIONS.REGION_CODE, region.regionCode())
                            .set(MEDIA_WATCH_REGIONS.JUSTWATCH_LINK, region.justwatchLink())
                            .set(MEDIA_WATCH_REGIONS.FETCHED_AT, fetchedOffset)
                            .set(MEDIA_WATCH_REGIONS.EXPIRES_AT, expiresOffset)
                            .onConflict(MEDIA_WATCH_REGIONS.MEDIA_ID, MEDIA_WATCH_REGIONS.REGION_CODE)
                            .doUpdate()
                            .set(MEDIA_WATCH_REGIONS.JUSTWATCH_LINK, region.justwatchLink())
                            .set(MEDIA_WATCH_REGIONS.FETCHED_AT, fetchedOffset)
                            .set(MEDIA_WATCH_REGIONS.EXPIRES_AT, expiresOffset)
            );

            for (WatchProviderEntry provider : region.providers()) {
                providerUpserts.add(
                        tx.insertInto(WATCH_PROVIDERS)
                                .set(WATCH_PROVIDERS.TMDB_PROVIDER_ID, provider.tmdbProviderId())
                                .set(WATCH_PROVIDERS.NAME, provider.name())
                                .set(WATCH_PROVIDERS.LOGO_PATH, provider.logoPath())
                                .onConflict(WATCH_PROVIDERS.TMDB_PROVIDER_ID)
                                .doUpdate()
                                .set(WATCH_PROVIDERS.NAME, provider.name())
                                .set(WATCH_PROVIDERS.LOGO_PATH, DSL.coalesce(DSL.val(provider.logoPath()), WATCH_PROVIDERS.LOGO_PATH))
                );
                mediaProviderInserts.add(
                        tx.insertInto(MEDIA_WATCH_PROVIDERS)
                                .set(MEDIA_WATCH_PROVIDERS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_WATCH_PROVIDERS.REGION_CODE, region.regionCode())
                                .set(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID, provider.tmdbProviderId())
                                .set(MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE, provider.monetizationType().name())
                                .onConflictDoNothing()
                );
            }
        }

        if (!providerUpserts.isEmpty()) {
            tx.batch(providerUpserts).execute();
        }
        tx.batch(regionUpserts).execute();
        tx.deleteFrom(MEDIA_WATCH_PROVIDERS)
                .where(MEDIA_WATCH_PROVIDERS.MEDIA_ID.eq(mediaUuid))
                .execute();
        if (!mediaProviderInserts.isEmpty()) {
            tx.batch(mediaProviderInserts).execute();
        }
    }

    private static void saveSystemTags(DSLContext tx, UUID mediaUuid, List<SystemTagSeed> tags) {
        if (tags.isEmpty()) {
            return;
        }
        List<String> slugs = new ArrayList<>(tags.size());
        List<Query> tagInserts = new ArrayList<>(tags.size());
        for (SystemTagSeed tag : tags) {
            slugs.add(tag.slug());
            tagInserts.add(
                    tx.insertInto(TAGS)
                            .set(TAGS.ID, UUID.randomUUID())
                            .set(TAGS.TMDB_KEYWORD_ID, tag.tmdbKeywordId())
                            .set(TAGS.SLUG, tag.slug())
                            .set(TAGS.LABEL, tag.label())
                            .set(TAGS.SOURCE, "SYSTEM")
                            .onConflictDoNothing()
            );
        }
        tx.batch(tagInserts).execute();

        Map<String, UUID> tagIdsBySlug = new HashMap<>();
        List<Record2<String, UUID>> rows = tx.select(TAGS.SLUG, TAGS.ID)
                .from(TAGS)
                .where(TAGS.SLUG.in(slugs))
                .fetch();
        for (Record2<String, UUID> row : rows) {
            tagIdsBySlug.put(row.value1(), row.value2());
        }

        List<Query> titleTagInserts = new ArrayList<>(tags.size());
        for (SystemTagSeed tag : tags) {
            UUID tagId = tagIdsBySlug.get(tag.slug());
            if (tagId != null) {
                titleTagInserts.add(
                        tx.insertInto(TITLE_TAGS)
                                .set(TITLE_TAGS.MEDIA_ID, mediaUuid)
                                .set(TITLE_TAGS.TAG_ID, tagId)
                                .set(TITLE_TAGS.VOTE_SCORE, 0)
                                .onConflictDoNothing()
                );
            }
        }
        if (!titleTagInserts.isEmpty()) {
            tx.batch(titleTagInserts).execute();
        }
    }

    private record StudioKey(StudioKind kind, long companyId) {
    }
}
