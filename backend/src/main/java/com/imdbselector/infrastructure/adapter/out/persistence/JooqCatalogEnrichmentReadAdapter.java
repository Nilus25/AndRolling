package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogEnrichmentReadPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.CrewJob;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.PersonId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioId;
import com.imdbselector.domain.valueobject.StudioKind;
import org.jooq.DSLContext;
import org.jooq.Record;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_COLLECTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_CREDITS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_PROVIDERS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_WATCH_REGIONS;
import static com.imdbselector.infrastructure.jooq.Tables.PEOPLE;
import static com.imdbselector.infrastructure.jooq.Tables.STUDIOS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCH_PROVIDERS;

public final class JooqCatalogEnrichmentReadAdapter implements CatalogEnrichmentReadPort {
    private final DSLContext dsl;
    private final MediaItemRepository mediaItemRepository;

    public JooqCatalogEnrichmentReadAdapter(DSLContext dsl, MediaItemRepository mediaItemRepository) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
    }

    @Override
    public Optional<MediaDetails> findDetails(MediaId mediaId, RegionCode watchRegion) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(watchRegion, "watchRegion must not be null");

        List<MediaItem> found = mediaItemRepository.findByIds(List.of(mediaId));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        MediaItem item = found.getFirst();
        UUID mediaUuid = mediaId.value();

        Franchise franchise = item.franchise() == null
                ? null
                : loadFranchise(item.franchise().franchiseTmdbId());

        List<CastMember> cast = new ArrayList<>();
        List<CrewMember> crew = new ArrayList<>();
        loadCredits(mediaUuid, cast, crew);

        List<Studio> studios = loadStudios(mediaUuid);
        RegionalAvailability availability = loadAvailability(mediaUuid, watchRegion);
        List<CommunityTag> tags = loadCommunityTags(mediaUuid);

        return Optional.of(new MediaDetails(item, franchise, cast, crew, studios, availability, tags));
    }

    private Franchise loadFranchise(long tmdbCollectionId) {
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
                .fetchOptional(r -> new Franchise(
                        r.get(MEDIA_COLLECTIONS.TMDB_COLLECTION_ID),
                        r.get(MEDIA_COLLECTIONS.NAME),
                        r.get(MEDIA_COLLECTIONS.POSTER_PATH),
                        r.get(MEDIA_COLLECTIONS.TOTAL_PARTS),
                        r.get(MEDIA_COLLECTIONS.FETCHED_AT).toInstant(),
                        r.get(MEDIA_COLLECTIONS.EXPIRES_AT).toInstant()
                ))
                .orElse(null);
    }

    private void loadCredits(UUID mediaUuid, List<CastMember> cast, List<CrewMember> crew) {
        List<Record> rows = dsl.select(
                        PEOPLE.ID,
                        PEOPLE.TMDB_PERSON_ID,
                        PEOPLE.NAME,
                        PEOPLE.PROFILE_PATH,
                        MEDIA_CREDITS.ROLE,
                        MEDIA_CREDITS.BILLING_ORDER
                )
                .from(MEDIA_CREDITS)
                .join(PEOPLE).on(PEOPLE.ID.eq(MEDIA_CREDITS.PERSON_ID))
                .where(MEDIA_CREDITS.MEDIA_ID.eq(mediaUuid))
                .orderBy(MEDIA_CREDITS.BILLING_ORDER.asc().nullsLast(), PEOPLE.NAME.asc())
                .fetch()
                .map(r -> (Record) r);

        for (Record r : rows) {
            Person person = new Person(
                    new PersonId(r.get(PEOPLE.ID)),
                    r.get(PEOPLE.TMDB_PERSON_ID),
                    r.get(PEOPLE.NAME),
                    r.get(PEOPLE.PROFILE_PATH)
            );
            String role = r.get(MEDIA_CREDITS.ROLE);
            if (JooqCatalogEnrichmentRepository.ROLE_ACTOR.equals(role)) {
                cast.add(new CastMember(person, r.get(MEDIA_CREDITS.BILLING_ORDER)));
            } else {
                crew.add(new CrewMember(person, CrewJob.valueOf(role)));
            }
        }
    }

    private List<Studio> loadStudios(UUID mediaUuid) {
        return dsl.select(
                        STUDIOS.ID,
                        STUDIOS.TMDB_COMPANY_ID,
                        STUDIOS.KIND,
                        STUDIOS.NAME,
                        STUDIOS.LOGO_PATH
                )
                .from(MEDIA_STUDIOS)
                .join(STUDIOS).on(STUDIOS.ID.eq(MEDIA_STUDIOS.STUDIO_ID))
                .where(MEDIA_STUDIOS.MEDIA_ID.eq(mediaUuid))
                .orderBy(STUDIOS.KIND.asc(), STUDIOS.NAME.asc())
                .fetch(r -> new Studio(
                        new StudioId(r.get(STUDIOS.ID)),
                        r.get(STUDIOS.TMDB_COMPANY_ID),
                        StudioKind.valueOf(r.get(STUDIOS.KIND)),
                        r.get(STUDIOS.NAME),
                        r.get(STUDIOS.LOGO_PATH)
                ));
    }

    private RegionalAvailability loadAvailability(UUID mediaUuid, RegionCode watchRegion) {
        Record regionRow = dsl.select(
                        MEDIA_WATCH_REGIONS.JUSTWATCH_LINK,
                        MEDIA_WATCH_REGIONS.FETCHED_AT,
                        MEDIA_WATCH_REGIONS.EXPIRES_AT
                )
                .from(MEDIA_WATCH_REGIONS)
                .where(MEDIA_WATCH_REGIONS.MEDIA_ID.eq(mediaUuid)
                        .and(MEDIA_WATCH_REGIONS.REGION_CODE.eq(watchRegion.value())))
                .fetchOne();

        if (regionRow == null) {
            return null;
        }

        List<StreamingOffer> offers = dsl.select(
                        WATCH_PROVIDERS.TMDB_PROVIDER_ID,
                        WATCH_PROVIDERS.NAME,
                        WATCH_PROVIDERS.LOGO_PATH,
                        MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE
                )
                .from(MEDIA_WATCH_PROVIDERS)
                .join(WATCH_PROVIDERS).on(WATCH_PROVIDERS.TMDB_PROVIDER_ID.eq(MEDIA_WATCH_PROVIDERS.TMDB_PROVIDER_ID))
                .where(MEDIA_WATCH_PROVIDERS.MEDIA_ID.eq(mediaUuid)
                        .and(MEDIA_WATCH_PROVIDERS.REGION_CODE.eq(watchRegion.value())))
                .orderBy(WATCH_PROVIDERS.NAME.asc())
                .fetch(r -> new StreamingOffer(
                        new StreamingService(
                                r.get(WATCH_PROVIDERS.TMDB_PROVIDER_ID),
                                r.get(WATCH_PROVIDERS.NAME),
                                r.get(WATCH_PROVIDERS.LOGO_PATH)
                        ),
                        JooqCatalogEnrichmentRepository.fromDbMonetization(r.get(MEDIA_WATCH_PROVIDERS.MONETIZATION_TYPE))
                ));

        return new RegionalAvailability(
                watchRegion,
                regionRow.get(MEDIA_WATCH_REGIONS.JUSTWATCH_LINK),
                offers,
                regionRow.get(MEDIA_WATCH_REGIONS.FETCHED_AT).toInstant(),
                regionRow.get(MEDIA_WATCH_REGIONS.EXPIRES_AT).toInstant()
        );
    }

    private List<CommunityTag> loadCommunityTags(UUID mediaUuid) {
        return dsl.select(
                        TAGS.ID,
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.TMDB_KEYWORD_ID,
                        TAGS.CURATED,
                        TAGS.BLOCKED,
                        TITLE_TAGS.VOTE_SCORE,
                        TITLE_TAGS.ADDED_BY
                )
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                .and(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.ge(0))
                .orderBy(TITLE_TAGS.VOTE_SCORE.desc(), TAGS.CURATED.desc(), TAGS.LABEL.asc())
                .fetch(r -> {
                    Tag tag = JooqWatchlistTagRepository.mapTag(r);
                    Integer score = r.get(TITLE_TAGS.VOTE_SCORE);
                    String rawAddedBy = r.get(TITLE_TAGS.ADDED_BY);
                    com.imdbselector.domain.valueobject.TagOrigin addedBy = rawAddedBy == null || rawAddedBy.isBlank()
                            ? tag.origin()
                            : com.imdbselector.domain.valueobject.TagOrigin.valueOf(rawAddedBy);
                    return new CommunityTag(tag, score == null ? 0 : score, addedBy);
                });
    }
}
