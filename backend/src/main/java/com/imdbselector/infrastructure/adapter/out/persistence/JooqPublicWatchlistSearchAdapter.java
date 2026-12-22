package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.port.out.WatchlistLikeRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.PublicSearchCursor;
import com.imdbselector.domain.valueobject.PublicWatchlistSort;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.OrderField;
import org.jooq.Record;
import org.jooq.Record3;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLISTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_SUBSCRIPTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAG_LINKS;

public final class JooqPublicWatchlistSearchAdapter implements PublicWatchlistSearchPort {
    private static final int OFFICIAL_SEARCH_LIMIT = 20;
    private static final int MAX_PUBLIC_TREE_TAGS = 200;
    private static final int MAX_PUBLIC_TREE_EDGES = 400;

    private final DSLContext dsl;
    private final WatchlistTagRepository tagRepository;
    private final WatchlistLikeRepository likeRepository;

    public JooqPublicWatchlistSearchAdapter(
            DSLContext dsl,
            WatchlistTagRepository tagRepository,
            WatchlistLikeRepository likeRepository
    ) {
        this.dsl = Objects.requireNonNull(dsl);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.likeRepository = Objects.requireNonNull(likeRepository);
    }

    public JooqPublicWatchlistSearchAdapter(DSLContext dsl, WatchlistTagRepository tagRepository) {
        this(dsl, tagRepository, new JooqWatchlistLikeRepository(dsl));
    }

    @Override
    public PublicWatchlistSearchPage search(LibrarySearchQuery query, UserId viewerId) {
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

        boolean isFirstPage = query.cursor() == null && query.offset() == 0;
        List<FetchedHit> officialHits = isFirstPage
                ? fetchHits(
                        baseCondition.and(WATCHLISTS.IS_OFFICIAL.isTrue()),
                        normalized,
                        query.sort(),
                        null,
                        OFFICIAL_SEARCH_LIMIT,
                        0
                )
                : List.of();

        int effectiveOffset = query.cursor() == null ? query.offset() : 0;
        List<FetchedHit> communityRaw = fetchHits(
                baseCondition.and(WATCHLISTS.IS_OFFICIAL.isFalse()),
                normalized,
                query.sort(),
                query.cursor(),
                query.limit() + 1,
                effectiveOffset
        );

        boolean hasMore = communityRaw.size() > query.limit();
        List<FetchedHit> communityPage = hasMore
                ? communityRaw.subList(0, query.limit())
                : communityRaw;

        String nextCursor = null;
        if (hasMore && !communityPage.isEmpty()) {
            FetchedHit last = communityPage.get(communityPage.size() - 1);
            nextCursor = buildCursorForHit(last, query.sort()).encode();
        }

        List<WatchlistId> allIds = new ArrayList<>(officialHits.size() + communityPage.size());
        for (FetchedHit fetched : officialHits) {
            allIds.add(fetched.hit().id());
        }
        for (FetchedHit fetched : communityPage) {
            allIds.add(fetched.hit().id());
        }

        Map<WatchlistId, List<Tag>> tagsById = tagRepository.findTagsByWatchlistIds(allIds);
        Set<WatchlistId> likedIds = viewerId == null
                ? Set.of()
                : likeRepository.findLikedWatchlistIds(viewerId, allIds);

        List<PublicWatchlistHit> enrichedOfficial = officialHits.stream()
                .map(fetched -> enrichHit(
                        fetched.hit(),
                        tagsById.getOrDefault(fetched.hit().id(), List.of()),
                        likedIds.contains(fetched.hit().id())
                ))
                .toList();
        List<PublicWatchlistHit> enrichedCommunity = communityPage.stream()
                .map(fetched -> enrichHit(
                        fetched.hit(),
                        tagsById.getOrDefault(fetched.hit().id(), List.of()),
                        likedIds.contains(fetched.hit().id())
                ))
                .toList();

        return new PublicWatchlistSearchPage(enrichedOfficial, enrichedCommunity, hasMore, nextCursor);
    }

    @Override
    public PublicTagTreeData loadPublicTagTree() {
        Field<Integer> watchlistCountField = DSL.countDistinct(WATCHLIST_TAGS.WATCHLIST_ID).as("watchlist_count");
        List<? extends Record> tagRows = dsl.select(
                        TAGS.ID,
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.TMDB_KEYWORD_ID,
                        TAGS.CURATED,
                        TAGS.BLOCKED,
                        watchlistCountField
                )
                .from(WATCHLIST_TAGS)
                .join(WATCHLISTS).on(WATCHLISTS.ID.eq(WATCHLIST_TAGS.WATCHLIST_ID))
                .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                .where(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name()))
                .and(WATCHLISTS.DELETED_AT.isNull())
                .and(TAGS.BLOCKED.isFalse())
                .groupBy(
                        TAGS.ID,
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.TMDB_KEYWORD_ID,
                        TAGS.CURATED,
                        TAGS.BLOCKED
                )
                .orderBy(watchlistCountField.desc(), TAGS.CURATED.desc(), TAGS.LABEL.asc())
                .limit(MAX_PUBLIC_TREE_TAGS)
                .fetch();

        if (tagRows.isEmpty()) {
            return new PublicTagTreeData(List.of(), List.of());
        }

        List<PublicTagNodeCount> tagCounts = new ArrayList<>(tagRows.size());
        List<String> includedSlugs = new ArrayList<>(tagRows.size());
        for (Record row : tagRows) {
            Tag tag = JooqWatchlistTagRepository.mapTag(row);
            Integer count = row.get(watchlistCountField);
            tagCounts.add(new PublicTagNodeCount(tag, count == null ? 0 : count));
            includedSlugs.add(tag.slug().value());
        }

        com.imdbselector.infrastructure.jooq.tables.Tags parentTag = TAGS.as("parent_tag");
        com.imdbselector.infrastructure.jooq.tables.Tags childTag = TAGS.as("child_tag");
        Field<Integer> edgeCountField = DSL.countDistinct(WATCHLIST_TAG_LINKS.WATCHLIST_ID).as("edge_count");
        List<Record3<String, String, Integer>> edgeRows = dsl.select(
                        parentTag.SLUG,
                        childTag.SLUG,
                        edgeCountField
                )
                .from(WATCHLIST_TAG_LINKS)
                .join(WATCHLISTS).on(WATCHLISTS.ID.eq(WATCHLIST_TAG_LINKS.WATCHLIST_ID))
                .join(parentTag).on(parentTag.ID.eq(WATCHLIST_TAG_LINKS.PARENT_TAG_ID))
                .join(childTag).on(childTag.ID.eq(WATCHLIST_TAG_LINKS.CHILD_TAG_ID))
                .where(WATCHLISTS.VISIBILITY.eq(WatchlistVisibility.PUBLIC.name()))
                .and(WATCHLISTS.DELETED_AT.isNull())
                .and(parentTag.BLOCKED.isFalse())
                .and(childTag.BLOCKED.isFalse())
                .and(parentTag.SLUG.in(includedSlugs))
                .and(childTag.SLUG.in(includedSlugs))
                .groupBy(parentTag.SLUG, childTag.SLUG)
                .orderBy(edgeCountField.desc(), parentTag.SLUG.asc(), childTag.SLUG.asc())
                .limit(MAX_PUBLIC_TREE_EDGES)
                .fetch();

        List<PublicTagEdge> edges = new ArrayList<>(edgeRows.size());
        for (Record3<String, String, Integer> edgeRow : edgeRows) {
            edges.add(new PublicTagEdge(
                    TagSlug.of(edgeRow.value1()),
                    TagSlug.of(edgeRow.value2()),
                    edgeRow.value3() == null ? 0 : edgeRow.value3()
            ));
        }
        return new PublicTagTreeData(tagCounts, edges);
    }

    private List<FetchedHit> fetchHits(
            Condition condition,
            String normalizedQuery,
            PublicWatchlistSort sort,
            PublicSearchCursor cursor,
            int limit,
            int offset
    ) {
        Field<Integer> itemCountExpr = DSL.field(
                DSL.selectCount()
                        .from(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.WATCHLIST_ID.eq(WATCHLISTS.ID))
        ).as("item_count");

        Field<Integer> subscriberCountExpr = DSL.field(
                DSL.selectCount()
                        .from(WATCHLIST_SUBSCRIPTIONS)
                        .where(WATCHLIST_SUBSCRIPTIONS.WATCHLIST_ID.eq(WATCHLISTS.ID))
        ).as("subscriber_count");

        boolean hasQuery = !normalizedQuery.isEmpty();
        Field<Integer> matchRankExpr;
        if (hasQuery) {
            String prefix = JooqWatchlistTagRepository.escapeLike(normalizedQuery) + "%";
            matchRankExpr = DSL.case_()
                    .when(DSL.lower(WATCHLISTS.NAME).eq(normalizedQuery), 0)
                    .when(DSL.lower(WATCHLISTS.NAME).like(prefix, '\\'), 1)
                    .otherwise(2)
                    .as("match_rank");
        } else {
            matchRankExpr = DSL.inline(0).as("match_rank");
        }

        Field<UUID> idAlias = WATCHLISTS.ID.as("w_id");
        Field<String> nameAlias = WATCHLISTS.NAME.as("w_name");
        Field<OffsetDateTime> updatedAtAlias = WATCHLISTS.UPDATED_AT.as("w_updated_at");
        Field<OffsetDateTime> createdAtAlias = WATCHLISTS.CREATED_AT.as("w_created_at");
        Field<UUID> ownerIdAlias = WATCHLISTS.OWNER_USER_ID.as("w_owner_user_id");
        Field<String> ownerNameAlias = USERS.NAME.as("owner_name");
        Field<Boolean> officialAlias = WATCHLISTS.IS_OFFICIAL.as("w_is_official");
        Field<Integer> likeCountAlias = WATCHLISTS.LIKE_COUNT.as("w_like_count");
        Field<String> liveOperatorAlias = WATCHLISTS.LIVE_OPERATOR.as("w_live_operator");

        Table<?> ranked = dsl.select(
                        idAlias,
                        nameAlias,
                        updatedAtAlias,
                        createdAtAlias,
                        ownerIdAlias,
                        ownerNameAlias,
                        officialAlias,
                        likeCountAlias,
                        liveOperatorAlias,
                        itemCountExpr,
                        subscriberCountExpr,
                        matchRankExpr
                )
                .from(WATCHLISTS)
                .leftJoin(USERS).on(USERS.ID.eq(WATCHLISTS.OWNER_USER_ID))
                .where(condition)
                .asTable("ranked_public_watchlists");

        Field<UUID> rId = ranked.field(idAlias);
        Field<String> rName = ranked.field(nameAlias);
        Field<OffsetDateTime> rUpdatedAt = ranked.field(updatedAtAlias);
        Field<OffsetDateTime> rCreatedAt = ranked.field(createdAtAlias);
        Field<UUID> rOwnerId = ranked.field(ownerIdAlias);
        Field<String> rOwnerName = ranked.field(ownerNameAlias);
        Field<Boolean> rOfficial = ranked.field(officialAlias);
        Field<Integer> rLikeCount = ranked.field(likeCountAlias);
        Field<String> rLiveOperator = ranked.field(liveOperatorAlias);
        Field<Integer> rItemCount = ranked.field(itemCountExpr);
        Field<Integer> rSubscriberCount = ranked.field(subscriberCountExpr);
        Field<Integer> rMatchRank = ranked.field(matchRankExpr);

        Condition cursorCondition = cursor == null
                ? DSL.trueCondition()
                : buildKeysetCondition(cursor, hasQuery, rMatchRank, rLikeCount, rSubscriberCount, rCreatedAt, rId);

        List<OrderField<?>> orderFields = buildOrderFields(
                sort,
                hasQuery,
                rMatchRank,
                rLikeCount,
                rSubscriberCount,
                rCreatedAt,
                rId
        );

        List<? extends Record> rows = dsl.select(
                        rId,
                        rName,
                        rUpdatedAt,
                        rCreatedAt,
                        rOwnerId,
                        rOwnerName,
                        rOfficial,
                        rLikeCount,
                        rLiveOperator,
                        rItemCount,
                        rSubscriberCount,
                        rMatchRank
                )
                .from(ranked)
                .where(cursorCondition)
                .orderBy(orderFields)
                .limit(limit)
                .offset(offset)
                .fetch();

        List<FetchedHit> results = new ArrayList<>(rows.size());
        for (Record row : rows) {
            int likeCount = row.get(rLikeCount) == null ? 0 : row.get(rLikeCount);
            int subscriberCount = row.get(rSubscriberCount) == null ? 0 : row.get(rSubscriberCount);
            int itemCount = row.get(rItemCount) == null ? 0 : row.get(rItemCount);
            int matchRank = row.get(rMatchRank) == null ? 0 : row.get(rMatchRank);
            Instant createdAt = row.get(rCreatedAt).toInstant();
            Instant updatedAt = row.get(rUpdatedAt).toInstant();
            LiveWatchlistOperator liveOperator = LiveWatchlistOperator.tryFromString(row.get(rLiveOperator)).orElse(null);

            PublicWatchlistHit hit = new PublicWatchlistHit(
                    new WatchlistId(row.get(rId)),
                    row.get(rName),
                    itemCount,
                    updatedAt,
                    row.get(rOwnerId) == null ? null : new UserId(row.get(rOwnerId)),
                    row.get(rOwnerName) == null ? "And... Rolling!" : row.get(rOwnerName),
                    Boolean.TRUE.equals(row.get(rOfficial)),
                    subscriberCount,
                    List.of(),
                    likeCount,
                    false,
                    liveOperator != null,
                    liveOperator,
                    createdAt
            );
            results.add(new FetchedHit(hit, matchRank));
        }
        return results;
    }

    private static List<OrderField<?>> buildOrderFields(
            PublicWatchlistSort sort,
            boolean hasQuery,
            Field<Integer> matchRank,
            Field<Integer> likeCount,
            Field<Integer> subscriberCount,
            Field<OffsetDateTime> createdAt,
            Field<UUID> id
    ) {
        List<OrderField<?>> orderFields = new ArrayList<>();
        if (hasQuery) {
            orderFields.add(matchRank.asc());
        }
        switch (sort) {
            case MOST_LIKED -> {
                orderFields.add(likeCount.desc());
                orderFields.add(subscriberCount.desc());
                orderFields.add(createdAt.desc());
                orderFields.add(id.desc());
            }
            case MOST_FOLLOWED -> {
                orderFields.add(subscriberCount.desc());
                orderFields.add(likeCount.desc());
                orderFields.add(createdAt.desc());
                orderFields.add(id.desc());
            }
            case NEWEST -> {
                orderFields.add(createdAt.desc());
                orderFields.add(id.desc());
            }
        }
        return orderFields;
    }

    private static Condition buildKeysetCondition(
            PublicSearchCursor cursor,
            boolean hasQuery,
            Field<Integer> matchRank,
            Field<Integer> likeCount,
            Field<Integer> subscriberCount,
            Field<OffsetDateTime> createdAt,
            Field<UUID> id
    ) {
        OffsetDateTime cursorCreatedAt = cursor.createdAt().atOffset(ZoneOffset.UTC);
        UUID cursorId = cursor.watchlistId().value();

        Condition tieBreakAfter = createdAt.lt(cursorCreatedAt)
                .or(createdAt.eq(cursorCreatedAt).and(id.lt(cursorId)));

        Condition sortAfter;
        switch (cursor.sort()) {
            case MOST_LIKED -> sortAfter = likeCount.lt(cursor.primaryCount())
                    .or(likeCount.eq(cursor.primaryCount()).and(subscriberCount.lt(cursor.secondaryCount())))
                    .or(likeCount.eq(cursor.primaryCount())
                            .and(subscriberCount.eq(cursor.secondaryCount()))
                            .and(tieBreakAfter));
            case MOST_FOLLOWED -> sortAfter = subscriberCount.lt(cursor.primaryCount())
                    .or(subscriberCount.eq(cursor.primaryCount()).and(likeCount.lt(cursor.secondaryCount())))
                    .or(subscriberCount.eq(cursor.primaryCount())
                            .and(likeCount.eq(cursor.secondaryCount()))
                            .and(tieBreakAfter));
            case NEWEST -> sortAfter = tieBreakAfter;
            default -> throw new IllegalStateException("Unexpected sort: " + cursor.sort());
        }

        if (!hasQuery) {
            return sortAfter;
        }
        return matchRank.gt(cursor.matchRank())
                .or(matchRank.eq(cursor.matchRank()).and(sortAfter));
    }

    private static PublicSearchCursor buildCursorForHit(FetchedHit fetched, PublicWatchlistSort sort) {
        PublicWatchlistHit hit = fetched.hit();
        int primaryCount;
        int secondaryCount;
        switch (sort) {
            case MOST_LIKED -> {
                primaryCount = hit.likeCount();
                secondaryCount = hit.subscriberCount();
            }
            case MOST_FOLLOWED -> {
                primaryCount = hit.subscriberCount();
                secondaryCount = hit.likeCount();
            }
            case NEWEST -> {
                primaryCount = 0;
                secondaryCount = 0;
            }
            default -> throw new IllegalStateException("Unexpected sort: " + sort);
        }
        return new PublicSearchCursor(
                sort,
                fetched.matchRank(),
                primaryCount,
                secondaryCount,
                hit.createdAt(),
                hit.id()
        );
    }

    private static PublicWatchlistHit enrichHit(
            PublicWatchlistHit hit,
            List<Tag> tags,
            boolean likedByMe
    ) {
        return new PublicWatchlistHit(
                hit.id(),
                hit.name(),
                hit.itemCount(),
                hit.updatedAt(),
                hit.ownerUserId(),
                hit.ownerName(),
                hit.official(),
                hit.subscriberCount(),
                tags,
                hit.likeCount(),
                likedByMe,
                hit.liveLinked(),
                hit.liveOperator(),
                hit.createdAt()
        );
    }

    private record FetchedHit(PublicWatchlistHit hit, int matchRank) {
    }
}
