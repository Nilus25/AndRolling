package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.OfferType;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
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
import java.util.LinkedHashMap;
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
    static final String ROLE_ACTOR = "ACTOR";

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

            if (enrichment.franchise() != null) {
                upsertFranchise(tx, enrichment.franchise(), nowInstant);
            }

            FranchisePlacement placement = enrichment.franchisePlacement();
            Long collectionId = placement != null ? placement.franchiseTmdbId() : null;
            Integer collectionPosition = placement != null ? placement.partNumber() : null;

            SeriesRun seriesRun = enrichment.seriesRun();
            Integer seasons = seriesRun != null ? seriesRun.seasons() : null;
            Integer episodes = seriesRun != null ? seriesRun.episodes() : null;
            String seriesStatus = seriesRun != null ? seriesRun.status() : null;
            String trailerKey = enrichment.trailer() != null ? enrichment.trailer().value() : null;

            tx.update(MEDIA_ITEMS)
                    .set(MEDIA_ITEMS.BACKDROP_PATH, DSL.coalesce(DSL.val(enrichment.backdropPath()), MEDIA_ITEMS.BACKDROP_PATH))
                    .set(MEDIA_ITEMS.TAGLINE, DSL.coalesce(DSL.val(enrichment.tagline()), MEDIA_ITEMS.TAGLINE))
                    .set(MEDIA_ITEMS.TRAILER_YOUTUBE_KEY, DSL.coalesce(DSL.val(trailerKey), MEDIA_ITEMS.TRAILER_YOUTUBE_KEY))
                    .set(MEDIA_ITEMS.TMDB_POPULARITY, enrichment.popularity())
                    .set(MEDIA_ITEMS.NUMBER_OF_SEASONS, DSL.coalesce(DSL.val(seasons), MEDIA_ITEMS.NUMBER_OF_SEASONS))
                    .set(MEDIA_ITEMS.NUMBER_OF_EPISODES, DSL.coalesce(DSL.val(episodes), MEDIA_ITEMS.NUMBER_OF_EPISODES))
                    .set(MEDIA_ITEMS.SERIES_STATUS, DSL.coalesce(DSL.val(seriesStatus), MEDIA_ITEMS.SERIES_STATUS))
                    .set(MEDIA_ITEMS.AWARDS_TEXT, DSL.coalesce(DSL.val(enrichment.awardsText()), MEDIA_ITEMS.AWARDS_TEXT))
                    .set(MEDIA_ITEMS.TMDB_COLLECTION_ID, DSL.coalesce(DSL.val(collectionId), MEDIA_ITEMS.TMDB_COLLECTION_ID))
                    .set(MEDIA_ITEMS.COLLECTION_POSITION, DSL.coalesce(DSL.val(collectionPosition), MEDIA_ITEMS.COLLECTION_POSITION))
                    .set(MEDIA_ITEMS.TMDB_ENRICHED_AT, enrichedAtInstant.atOffset(ZoneOffset.UTC))
                    .set(MEDIA_ITEMS.TMDB_EXPIRES_AT, expiresAtInstant.atOffset(ZoneOffset.UTC))
                    .set(MEDIA_ITEMS.UPDATED_AT, now)
                    .where(MEDIA_ITEMS.ID.eq(mediaUuid))
                    .execute();

            saveCredits(tx, mediaUuid, enrichment.cast(), enrichment.crew());
            saveStudios(tx, mediaUuid, enrichment.studios());
            saveWatchAvailability(tx, mediaUuid, enrichment.availability(), nowInstant);
            saveSystemTags(tx, mediaUuid, enrichment.systemTags());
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
    public Optional<Franchise> findFranchise(long tmdbCollectionId) {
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
                .fetchOptional(record -> new Franchise(
                        record.get(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID),
                        record.get(MEDIA_COLLECTIONS.NAME),
                        record.get(MEDIA_COLLECTIONS.POSTER_PATH),
                        record.get(MEDIA_COLLECTIONS.TOTAL_PARTS),
                        record.get(MEDIA_COLLECTIONS.FETCHED_AT).toInstant(),
                        record.get(MEDIA_COLLECTIONS.EXPIRES_AT).toInstant()
                ));
    }

    @Override
    public void saveFranchise(Franchise franchise) {
        Objects.requireNonNull(franchise, "franchise must not be null");
        Instant maxExpiry = franchise.fetchedAt().plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
        Instant boundedExpiry = franchise.expiresAt().isAfter(maxExpiry) ? maxExpiry : franchise.expiresAt();
        dsl.insertInto(MEDIA_COLLECTIONS)
                .set(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID, franchise.tmdbCollectionId())
                .set(MEDIA_COLLECTIONS.NAME, franchise.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, franchise.posterPath())
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, franchise.totalParts())
                .set(MEDIA_COLLECTIONS.FETCHED_AT, franchise.fetchedAt().atOffset(ZoneOffset.UTC))
                .set(MEDIA_COLLECTIONS.EXPIRES_AT, boundedExpiry.atOffset(ZoneOffset.UTC))
                .onConflict(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID)
                .doUpdate()
                .set(MEDIA_COLLECTIONS.NAME, franchise.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, franchise.posterPath())
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, franchise.totalParts())
                .set(MEDIA_COLLECTIONS.FETCHED_AT, franchise.fetchedAt().atOffset(ZoneOffset.UTC))
                .set(MEDIA_COLLECTIONS.EXPIRES_AT, boundedExpiry.atOffset(ZoneOffset.UTC))
                .execute();
    }

    private static void upsertFranchise(DSLContext tx, Franchise franchise, Instant nowInstant) {
        OffsetDateTime fetchedOffset = franchise.fetchedAt().atOffset(ZoneOffset.UTC);
        Instant maxExpiry = franchise.fetchedAt().plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
        Instant boundedExpiry = franchise.expiresAt().isAfter(maxExpiry) ? maxExpiry : franchise.expiresAt();
        OffsetDateTime expiresOffset = boundedExpiry.atOffset(ZoneOffset.UTC);
        if (expiresOffset.isBefore(fetchedOffset)) {
            expiresOffset = nowInstant.plus(MAX_TTL_DAYS, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC);
        }
        tx.insertInto(MEDIA_COLLECTIONS)
                .set(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID, franchise.tmdbCollectionId())
                .set(MEDIA_COLLECTIONS.NAME, franchise.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, franchise.posterPath())
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, franchise.totalParts())
                .set(MEDIA_COLLECTIONS.FETCHED_AT, fetchedOffset)
                .set(MEDIA_COLLECTIONS.EXPIRES_AT, expiresOffset)
                .onConflict(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID)
                .doUpdate()
                .set(MEDIA_COLLECTIONS.NAME, franchise.name())
                .set(MEDIA_COLLECTIONS.POSTER_PATH, DSL.coalesce(DSL.val(franchise.posterPath()), MEDIA_COLLECTIONS.POSTER_PATH))
                .set(MEDIA_COLLECTIONS.TOTAL_PARTS, DSL.coalesce(DSL.val(franchise.totalParts()), MEDIA_COLLECTIONS.TOTAL_PARTS))
                .execute();
    }

    private static void saveCredits(
            DSLContext tx,
            UUID mediaUuid,
            List<CastMember> cast,
            List<CrewMember> crew
    ) {
        if (cast.isEmpty() && crew.isEmpty()) {
            return;
        }
        Map<Long, Person> peopleByTmdbId = new LinkedHashMap<>();
        for (CastMember member : cast) {
            peopleByTmdbId.putIfAbsent(member.person().tmdbPersonId(), member.person());
        }
        for (CrewMember member : crew) {
            peopleByTmdbId.putIfAbsent(member.person().tmdbPersonId(), member.person());
        }

        List<Query> personUpserts = new ArrayList<>(peopleByTmdbId.size());
        for (Person person : peopleByTmdbId.values()) {
            personUpserts.add(
                    tx.insertInto(PEOPLE)
                            .set(PEOPLE.ID, person.id().value())
                            .set(PEOPLE.TMDB_PERSON_ID, person.tmdbPersonId())
                            .set(PEOPLE.NAME, person.name())
                            .set(PEOPLE.PROFILE_PATH, person.profilePath())
                            .onConflict(PEOPLE.TMDB_PERSON_ID)
                            .doUpdate()
                            .set(PEOPLE.NAME, person.name())
                            .set(PEOPLE.PROFILE_PATH, DSL.coalesce(DSL.val(person.profilePath()), PEOPLE.PROFILE_PATH))
            );
        }
        tx.batch(personUpserts).execute();

        Map<Long, UUID> personIdsByTmdbId = tx.select(PEOPLE.TMDB_PERSON_ID, PEOPLE.ID)
                .from(PEOPLE)
                .where(PEOPLE.TMDB_PERSON_ID.in(peopleByTmdbId.keySet()))
                .fetchMap(PEOPLE.TMDB_PERSON_ID, PEOPLE.ID);

        tx.deleteFrom(MEDIA_CREDITS)
                .where(MEDIA_CREDITS.MEDIA_ID.eq(mediaUuid))
                .execute();

        List<Query> creditInserts = new ArrayList<>(cast.size() + crew.size());
        for (CastMember member : cast) {
            UUID personId = personIdsByTmdbId.get(member.person().tmdbPersonId());
            if (personId != null) {
                creditInserts.add(
                        tx.insertInto(MEDIA_CREDITS)
                                .set(MEDIA_CREDITS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_CREDITS.PERSON_ID, personId)
                                .set(MEDIA_CREDITS.ROLE, ROLE_ACTOR)
                                .set(MEDIA_CREDITS.BILLING_ORDER, member.billingOrder())
                                .onConflictDoNothing()
                );
            }
        }
        for (CrewMember member : crew) {
            UUID personId = personIdsByTmdbId.get(member.person().tmdbPersonId());
            if (personId != null) {
                creditInserts.add(
                        tx.insertInto(MEDIA_CREDITS)
                                .set(MEDIA_CREDITS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_CREDITS.PERSON_ID, personId)
                                .set(MEDIA_CREDITS.ROLE, member.job().name())
                                .set(MEDIA_CREDITS.BILLING_ORDER, (Short) null)
                                .onConflictDoNothing()
                );
            }
        }
        if (!creditInserts.isEmpty()) {
            tx.batch(creditInserts).execute();
        }
    }

    private static void saveStudios(DSLContext tx, UUID mediaUuid, List<Studio> studios) {
        if (studios.isEmpty()) {
            return;
        }
        List<Long> companyIds = new ArrayList<>(studios.size());
        List<Query> studioUpserts = new ArrayList<>(studios.size());
        for (Studio studio : studios) {
            companyIds.add(studio.tmdbCompanyId());
            studioUpserts.add(
                    tx.insertInto(STUDIOS)
                            .set(STUDIOS.ID, studio.id().value())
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
        for (Studio studio : studios) {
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
            List<RegionalAvailability> regions,
            Instant nowInstant
    ) {
        if (regions.isEmpty()) {
            return;
        }
        List<Query> providerUpserts = new ArrayList<>();
        List<Query> regionUpserts = new ArrayList<>(regions.size());
        List<Query> mediaProviderInserts = new ArrayList<>();

        for (RegionalAvailability region : regions) {
            Instant fetched = region.fetchedAt() != null ? region.fetchedAt() : nowInstant;
            Instant maxExpiry = fetched.plus(MAX_TTL_DAYS, ChronoUnit.DAYS);
            Instant boundedExpiry = region.expiresAt().isAfter(maxExpiry) ? maxExpiry : region.expiresAt();
            OffsetDateTime fetchedOffset = fetched.atOffset(ZoneOffset.UTC);
            OffsetDateTime expiresOffset = boundedExpiry.atOffset(ZoneOffset.UTC);

            regionUpserts.add(
                    tx.insertInto(MEDIA_WATCH_REGIONS)
                            .set(MEDIA_WATCH_REGIONS.MEDIA_ID, mediaUuid)
                            .set(MEDIA_WATCH_REGIONS.REGION_CODE, region.region().value())
                            .set(MEDIA_WATCH_REGIONS.JUSTWATCH_LINK, region.justWatchLink())
                            .set(MEDIA_WATCH_REGIONS.FETCHED_AT, fetchedOffset)
                            .set(MEDIA_WATCH_REGIONS.EXPIRES_AT, expiresOffset)
                            .onConflict(MEDIA_WATCH_REGIONS.MEDIA_ID, MEDIA_WATCH_REGIONS.REGION_CODE)
                            .doUpdate()
                            .set(MEDIA_WATCH_REGIONS.JUSTWATCH_LINK, region.justWatchLink())
                            .set(MEDIA_WATCH_REGIONS.FETCHED_AT, fetchedOffset)
                            .set(MEDIA_WATCH_REGIONS.EXPIRES_AT, expiresOffset)
            );

            for (StreamingOffer offer : region.offers()) {
                StreamingService service = offer.service();
                providerUpserts.add(
                        tx.insertInto(WATCH_PROVIDERS)
                                .set(WATCH_PROVIDERS.TMDB_PROVIDER_ID, service.tmdbProviderId())
                                .set(WATCH_PROVIDERS.NAME, service.name())
                                .set(WATCH_PROVIDERS.LOGO_PATH, service.logoPath())
                                .onConflict(WATCH_PROVIDERS.TMDB_PROVIDER_ID)
                                .doUpdate()
                                .set(WATCH_PROVIDERS.NAME, service.name())
                                .set(WATCH_PROVIDERS.LOGO_PATH, DSL.coalesce(DSL.val(service.logoPath()), WATCH_PROVIDERS.LOGO_PATH))
                );
                mediaProviderInserts.add(
                        tx.insertInto(MEDIA_WATCH_PROVIDERS)
                                .set(MEDIA_WATCH_PROVIDERS.MEDIA_ID, mediaUuid)
                                .set(MEDIA_WATCH_PROVIDERS.REGION_CODE, region.region().value())
                                .set(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID, service.tmdbProviderId())
                                .set(MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE, toDbMonetization(offer.type()))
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

    private static void saveSystemTags(DSLContext tx, UUID mediaUuid, List<Tag> tags) {
        if (tags.isEmpty()) {
            return;
        }
        List<String> slugs = new ArrayList<>(tags.size());
        List<Query> tagInserts = new ArrayList<>(tags.size());
        for (Tag tag : tags) {
            slugs.add(tag.slug().value());
            tagInserts.add(
                    tx.insertInto(TAGS)
                            .set(TAGS.ID, tag.id().value())
                            .set(TAGS.TMDB_KEYWORD_ID, tag.tmdbKeywordId())
                            .set(TAGS.SLUG, tag.slug().value())
                            .set(TAGS.LABEL, tag.label())
                            .set(TAGS.SOURCE, tag.origin().name())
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
        for (Tag tag : tags) {
            UUID tagId = tagIdsBySlug.get(tag.slug().value());
            if (tagId != null) {
                titleTagInserts.add(
                        tx.insertInto(TITLE_TAGS)
                                .set(TITLE_TAGS.MEDIA_ID, mediaUuid)
                                .set(TITLE_TAGS.TAG_ID, tagId)
                                .set(TITLE_TAGS.VOTE_SCORE, 0)
                                .set(TITLE_TAGS.ADDED_BY, "SYSTEM")
                                .onConflict(TITLE_TAGS.MEDIA_ID, TITLE_TAGS.TAG_ID)
                                .doUpdate()
                                .set(TITLE_TAGS.ADDED_BY, "SYSTEM")
                );
            }
        }
        if (!titleTagInserts.isEmpty()) {
            tx.batch(titleTagInserts).execute();
        }
    }

    static String toDbMonetization(OfferType type) {
        return switch (type) {
            case SUBSCRIPTION -> "FLATRATE";
            case FREE -> "FREE";
            case WITH_ADS -> "ADS";
            case RENT -> "RENT";
            case BUY -> "BUY";
        };
    }

    static OfferType fromDbMonetization(String raw) {
        return switch (raw) {
            case "FLATRATE" -> OfferType.SUBSCRIPTION;
            case "FREE" -> OfferType.FREE;
            case "ADS" -> OfferType.WITH_ADS;
            case "RENT" -> OfferType.RENT;
            case "BUY" -> OfferType.BUY;
            default -> throw new IllegalArgumentException("Unknown monetization type: " + raw);
        };
    }

    private record StudioKey(StudioKind kind, long companyId) {
    }
}
