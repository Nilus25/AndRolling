package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record8;
import org.jooq.impl.DSL;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_SUBSCRIPTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAGS;

public final class JooqPublicWatchlistSearchAdapter implements PublicWatchlistSearchPort {
    private static final int OFFICIAL_SEARCH_LIMIT = 20;

    private final DSLContext dsl;
    private final WatchlistTagRepository tagRepository;

    public JooqPublicWatchlistSearchAdapter(DSLContext dsl, WatchlistTagRepository tagRepository) {
        this.dsl = Objects.requireNonNull(dsl);
        this.tagRepository = Objects.requireNonNull(tagRepository);
    }

    @Override
    public PublicWatchlistSearchPage search(LibrarySearchQuery query) {
        Condition baseCondition = WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name())
                .and(WATCHLISTS.DELETED_AT.isNull());

        if (query.tagSlug() != null) {
            baseCondition = baseCondition.and(DSL.exists(
                    DSL.selectOne()
                            .from(WATCHLIST_TAGS)
                            .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                            .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(WATCHLISTS.ID)
                                    .and(TAGS.SLUG.eq(query.tagSlug().value())))
            ));
        }

        String normalized = query.query().toLowerCase(Locale.ROOT);
        if (!normalized.isEmpty()) {
            String escaped = JooqWatchlistTagRepository.escapeLike(normalized);
            String contains = "%" + escaped + "%";
            Condition textMatch = DSL.lower(WATCHLISTS.NAME).like(contains, '\\')
                    .or(DSL.lower(USERS.NAME).like(contains, '\\'))
                    .or(DSL.exists(
                            DSL.selectOne()
                                    .from(WATCHLIST_TAGS)
                                    .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                                    .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(WATCHLISTS.ID)
                                            .and(DSL.lower(TAGS.LABEL).like(contains, '\\')))
                    ));
            baseCondition = baseCondition.and(textMatch);
        }

        List<PublicWatchlistHit> officialHits = query.offset() == 0
                ? fetchHits(baseCondition.and(WATCHLISTS.IS_OFFICIAL.isTrue()), normalized, OFFICIAL_SEARCH_LIMIT, 0)
                : List.of();

        List<PublicWatchlistHit> communityRaw = fetchHits(
                baseCondition.and(WATCHLISTS.IS_OFFICIAL.isFalse()),
                normalized,
                query.limit() + 1,
                query.offset());

        boolean hasMore = communityRaw.size() > query.limit();
        List<PublicWatchlistHit> communityHits = hasMore
                ? communityRaw.subList(0, query.limit())
                : communityRaw;

        List<WatchlistId> allIds = new ArrayList<>(officialHits.size() + communityHits.size());
        officialHits.forEach(h -> allIds.add(h.id()));
        communityHits.forEach(h -> allIds.add(h.id()));
        Map<WatchlistId, List<WatchlistTag>> tagsById = tagRepository.findTagsByWatchlistIds(allIds);

        List<PublicWatchlistHit> enrichedOfficial = officialHits.stream()
                .map(h -> withTags(h, tagsById.getOrDefault(h.id(), List.of())))
                .toList();
        List<PublicWatchlistHit> enrichedCommunity = communityHits.stream()
                .map(h -> withTags(h, tagsById.getOrDefault(h.id(), List.of())))
                .toList();

        return new PublicWatchlistSearchPage(enrichedOfficial, enrichedCommunity, hasMore);
    }

    private List<PublicWatchlistHit> fetchHits(Condition condition, String normalizedQuery, int limit, int offset) {
        Field<Integer> itemCountField = DSL.field(
                DSL.selectCount()
                        .from(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(WATCHLISTS.ID))
        ).as("item_count");

        Field<Integer> subscriberCountField = DSL.field(
                DSL.selectCount()
                        .from(WATCHLIST_SUBSCRIPTIONS)
                        .where(WATCHLIST_SUBSCRIPTIONS.WATCHLIST_ID.eq(WATCHLISTS.ID))
        ).as("subscriber_count");

        List<OrderField<?>> orderFields = new ArrayList<>();
        if (!normalizedQuery.isEmpty()) {
            String prefix = JooqWatchlistTagRepository.escapeLike(normalizedQuery) + "%";
            Field<Integer> matchRank = DSL.case_()
                    .when(DSL.lower(WATCHLISTS.NAME).eq(normalizedQuery), 0)
                    .when(DSL.lower(WATCHLISTS.NAME).like(prefix, '\\'), 1)
                    .otherwise(2);
            orderFields.add(matchRank.asc());
        }
        orderFields.add(subscriberCountField.desc());
        orderFields.add(WATCHLISTS.CREATED_AT.desc());

        List<Record8<UUID, String, OffsetDateTime, UUID, String, Boolean, Integer, Integer>> rows = dsl
                .select(
                        WATCHLISTS.ID,
                        WATCHLISTS.NAME,
                        WATCHLISTS.UPDATED_AT,
                        WATCHLISTS.OWNER_USER_ID,
                        USERS.NAME,
                        WATCHLISTS.IS_OFFICIAL,
                        itemCountField,
                        subscriberCountField
                )
                .from(WATCHLISTS)
                .leftJoin(USERS).on(USERS.ID.eq(WATCHLISTS.OWNER_USER_ID))
                .where(condition)
                .orderBy(orderFields)
                .limit(limit)
                .offset(offset)
                .fetch();

        return rows.stream()
                .map(r -> new PublicWatchlistHit(
                        new WatchlistId(r.get(WATCHLISTS.ID)),
                        r.get(WATCHLISTS.NAME),
                        r.get(itemCountField) == null ? 0 : r.get(itemCountField),
                        r.get(WATCHLISTS.UPDATED_AT).toInstant(),
                        r.get(WATCHLISTS.OWNER_USER_ID) == null ? null : new UserId(r.get(WATCHLISTS.OWNER_USER_ID)),
                        r.get(USERS.NAME) == null ? "And... Rolling!" : r.get(USERS.NAME),
                        Boolean.TRUE.equals(r.get(WATCHLISTS.IS_OFFICIAL)),
                        r.get(subscriberCountField) == null ? 0 : r.get(subscriberCountField),
                        List.of()
                ))
                .toList();
    }

    private static PublicWatchlistHit withTags(PublicWatchlistHit hit, List<WatchlistTag> tags) {
        return new PublicWatchlistHit(
                hit.id(),
                hit.name(),
                hit.itemCount(),
                hit.updatedAt(),
                hit.ownerUserId(),
                hit.ownerName(),
                hit.official(),
                hit.subscriberCount(),
                tags
        );
    }
}
