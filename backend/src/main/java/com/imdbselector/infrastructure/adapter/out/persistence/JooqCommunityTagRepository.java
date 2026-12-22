package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Record2;
import org.jooq.Record3;
import org.jooq.Record4;
import org.jooq.Result;
import org.jooq.impl.DSL;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TAG_VOTES;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAG_LINKS;

public final class JooqCommunityTagRepository implements CommunityTagRepository {
    private final DSLContext dsl;

    public JooqCommunityTagRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public Optional<Tag> findBySlug(TagSlug slug) {
        Objects.requireNonNull(slug, "slug must not be null");
        return dsl.select(
                        TAGS.ID,
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.TMDB_KEYWORD_ID,
                        TAGS.CURATED,
                        TAGS.BLOCKED
                )
                .from(TAGS)
                .where(TAGS.SLUG.eq(slug.value()))
                .fetchOptional(JooqWatchlistTagRepository::mapTag);
    }

    @Override
    public List<CommunityTag> findVisibleByMediaId(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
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
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaId.value()))
                .and(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.ge(0))
                .orderBy(TITLE_TAGS.VOTE_SCORE.desc(), TAGS.CURATED.desc(), TAGS.LABEL.asc())
                .fetch(JooqCommunityTagRepository::mapCommunityTag);
    }

    @Override
    public Map<TagSlug, Short> findUserVotesForMedia(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Result<Record2<String, Short>> rows = dsl.select(TAGS.SLUG, TAG_VOTES.VOTE)
                .from(TAG_VOTES)
                .join(TAGS).on(TAGS.ID.eq(TAG_VOTES.TAG_ID))
                .where(TAG_VOTES.USER_ID.eq(userId.value()))
                .and(TAG_VOTES.MEDIA_ID.eq(mediaId.value()))
                .and(TAGS.BLOCKED.isFalse())
                .fetch();
        Map<TagSlug, Short> votes = new LinkedHashMap<>();
        for (Record2<String, Short> row : rows) {
            votes.put(TagSlug.of(row.value1()), row.value2());
        }
        return votes;
    }

    @Override
    public List<CommunityTag> findUserDownvotedHiddenByMediaId(UserId userId, MediaId mediaId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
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
                .from(TAG_VOTES)
                .join(TITLE_TAGS).on(
                        TITLE_TAGS.MEDIA_ID.eq(TAG_VOTES.MEDIA_ID)
                                .and(TITLE_TAGS.TAG_ID.eq(TAG_VOTES.TAG_ID))
                )
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .where(TAG_VOTES.USER_ID.eq(userId.value()))
                .and(TAG_VOTES.MEDIA_ID.eq(mediaId.value()))
                .and(TAG_VOTES.VOTE.eq((short) -1))
                .and(TAGS.BLOCKED.isFalse())
                .and(TITLE_TAGS.VOTE_SCORE.lt(0))
                .orderBy(TAGS.LABEL.asc())
                .fetch(JooqCommunityTagRepository::mapCommunityTag);
    }

    @Override
    public List<TagSearchOption> searchCommunityTags(String query, int limit) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Field<Integer> usageCount = DSL.coalesce(
                DSL.sum(DSL.when(TITLE_TAGS.VOTE_SCORE.ge(0), 1).otherwise(0)).cast(Integer.class),
                0
        ).as("usage_count");

        if (normalized.isEmpty()) {
            return dsl.select(
                            TAGS.SLUG,
                            TAGS.LABEL,
                            TAGS.SOURCE,
                            TAGS.CURATED,
                            usageCount
                    )
                    .from(TAGS)
                    .leftJoin(TITLE_TAGS).on(TITLE_TAGS.TAG_ID.eq(TAGS.ID))
                    .where(TAGS.BLOCKED.isFalse())
                    .groupBy(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.CURATED)
                    .orderBy(TAGS.CURATED.desc(), usageCount.desc(), TAGS.LABEL.asc())
                    .limit(limit)
                    .fetch(JooqCommunityTagRepository::mapSearchOption);
        }

        String escaped = JooqWatchlistTagRepository.escapeLike(normalized);
        String contains = "%" + escaped + "%";
        String prefix = escaped + "%";
        Condition matchCondition = TAGS.BLOCKED.isFalse()
                .and(DSL.lower(TAGS.LABEL).like(contains, '\\')
                        .or(DSL.lower(TAGS.SLUG).like(contains, '\\')));

        Field<Integer> matchRank = DSL.case_()
                .when(DSL.lower(TAGS.SLUG).eq(normalized).or(DSL.lower(TAGS.LABEL).eq(normalized)), 0)
                .when(DSL.lower(TAGS.LABEL).like(prefix, '\\').or(DSL.lower(TAGS.SLUG).like(prefix, '\\')), 1)
                .otherwise(2);

        return dsl.select(
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.CURATED,
                        usageCount
                )
                .from(TAGS)
                .leftJoin(TITLE_TAGS).on(TITLE_TAGS.TAG_ID.eq(TAGS.ID))
                .where(matchCondition)
                .groupBy(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.CURATED)
                .orderBy(matchRank.asc(), TAGS.CURATED.desc(), usageCount.desc(), TAGS.LABEL.asc())
                .limit(limit)
                .fetch(JooqCommunityTagRepository::mapSearchOption);
    }

    @Override
    public int countUserAttachedTags(MediaId mediaId) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Integer count = dsl.selectCount()
                .from(TITLE_TAGS)
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaId.value()))
                .and(TITLE_TAGS.ADDED_BY.eq(TagOrigin.USER.name()))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public int countTagsCreatedByUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Integer count = dsl.selectCount()
                .from(TAGS)
                .where(TAGS.CREATED_BY_USER_ID.eq(userId.value()))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public CommunityTag attachAndUpvote(
            UserId actorId,
            MediaId mediaId,
            TagSlug slug,
            String label,
            Instant now
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(slug, "slug must not be null");
        Objects.requireNonNull(now, "now must not be null");

        OffsetDateTime nowOffset = now.atOffset(ZoneOffset.UTC);
        Tag tag = findBySlug(slug).orElse(null);
        if (tag == null) {
            String normalizedLabel = Tag.normalizeUserLabel(label);
            dsl.insertInto(TAGS)
                    .set(TAGS.ID, UUID.randomUUID())
                    .set(TAGS.TMDB_KEYWORD_ID, (Long) null)
                    .set(TAGS.SLUG, slug.value())
                    .set(TAGS.LABEL, normalizedLabel)
                    .set(TAGS.SOURCE, TagOrigin.USER.name())
                    .set(TAGS.CURATED, false)
                    .set(TAGS.BLOCKED, false)
                    .set(TAGS.CREATED_BY_USER_ID, actorId.value())
                    .onConflict(TAGS.SLUG)
                    .doNothing()
                    .execute();
            tag = findBySlug(slug)
                    .orElseThrow(() -> new IllegalStateException("Failed to resolve tag for slug: " + slug.value()));
        }
        if (tag.blocked()) {
            throw new IllegalArgumentException("This tag is not allowed");
        }

        UUID mediaUuid = mediaId.value();
        UUID tagUuid = tag.id().value();

        dsl.insertInto(TITLE_TAGS)
                .set(TITLE_TAGS.MEDIA_ID, mediaUuid)
                .set(TITLE_TAGS.TAG_ID, tagUuid)
                .set(TITLE_TAGS.VOTE_SCORE, 0)
                .set(TITLE_TAGS.ADDED_BY, TagOrigin.USER.name())
                .set(TITLE_TAGS.CREATED_AT, nowOffset)
                .onConflict(TITLE_TAGS.MEDIA_ID, TITLE_TAGS.TAG_ID)
                .doNothing()
                .execute();

        Record2<Integer, String> locked = dsl.select(TITLE_TAGS.VOTE_SCORE, TITLE_TAGS.ADDED_BY)
                .from(TITLE_TAGS)
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            throw new IllegalStateException("Failed to lock title_tags row for slug: " + slug.value());
        }

        int currentScore = locked.value1() == null ? 0 : locked.value1();
        TagOrigin addedBy = parseOrigin(locked.value2(), tag.origin());

        Short existingVote = dsl.select(TAG_VOTES.VOTE)
                .from(TAG_VOTES)
                .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                .and(TAG_VOTES.USER_ID.eq(actorId.value()))
                .fetchOne(TAG_VOTES.VOTE);

        int delta = existingVote == null ? 1 : 1 - existingVote;
        dsl.insertInto(TAG_VOTES)
                .set(TAG_VOTES.MEDIA_ID, mediaUuid)
                .set(TAG_VOTES.TAG_ID, tagUuid)
                .set(TAG_VOTES.USER_ID, actorId.value())
                .set(TAG_VOTES.VOTE, (short) 1)
                .set(TAG_VOTES.CREATED_AT, nowOffset)
                .onConflict(TAG_VOTES.MEDIA_ID, TAG_VOTES.TAG_ID, TAG_VOTES.USER_ID)
                .doUpdate()
                .set(TAG_VOTES.VOTE, (short) 1)
                .set(TAG_VOTES.CREATED_AT, nowOffset)
                .execute();

        int nextScore = currentScore + delta;
        if (delta != 0) {
            dsl.update(TITLE_TAGS)
                    .set(TITLE_TAGS.VOTE_SCORE, nextScore)
                    .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                    .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                    .execute();
        }
        return new CommunityTag(tag, nextScore, addedBy);
    }

    @Override
    public VoteMutationResult castOrClearVote(
            UserId actorId,
            MediaId mediaId,
            TagSlug slug,
            short vote,
            Instant now
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(slug, "slug must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (vote != -1 && vote != 0 && vote != 1) {
            throw new IllegalArgumentException("Vote must be -1, 0, or 1");
        }

        Tag tag = findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + slug.value()));
        if (tag.blocked()) {
            throw new IllegalArgumentException("This tag is not allowed");
        }

        UUID mediaUuid = mediaId.value();
        UUID tagUuid = tag.id().value();
        OffsetDateTime nowOffset = now.atOffset(ZoneOffset.UTC);

        Record2<Integer, String> locked = dsl.select(TITLE_TAGS.VOTE_SCORE, TITLE_TAGS.ADDED_BY)
                .from(TITLE_TAGS)
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            throw new ResourceNotFoundException("Tag is not attached to this title: " + slug.value());
        }

        int currentScore = locked.value1() == null ? 0 : locked.value1();
        TagOrigin addedBy = parseOrigin(locked.value2(), tag.origin());

        Short existingVote = dsl.select(TAG_VOTES.VOTE)
                .from(TAG_VOTES)
                .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                .and(TAG_VOTES.USER_ID.eq(actorId.value()))
                .fetchOne(TAG_VOTES.VOTE);

        int delta;
        if (vote == 0) {
            delta = existingVote == null ? 0 : -existingVote;
            if (existingVote != null) {
                dsl.deleteFrom(TAG_VOTES)
                        .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                        .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                        .and(TAG_VOTES.USER_ID.eq(actorId.value()))
                        .execute();
            }
        } else {
            delta = existingVote == null ? vote : vote - existingVote;
            dsl.insertInto(TAG_VOTES)
                    .set(TAG_VOTES.MEDIA_ID, mediaUuid)
                    .set(TAG_VOTES.TAG_ID, tagUuid)
                    .set(TAG_VOTES.USER_ID, actorId.value())
                    .set(TAG_VOTES.VOTE, vote)
                    .set(TAG_VOTES.CREATED_AT, nowOffset)
                    .onConflict(TAG_VOTES.MEDIA_ID, TAG_VOTES.TAG_ID, TAG_VOTES.USER_ID)
                    .doUpdate()
                    .set(TAG_VOTES.VOTE, vote)
                    .set(TAG_VOTES.CREATED_AT, nowOffset)
                    .execute();
        }

        int nextScore = currentScore + delta;
        if (addedBy == TagOrigin.USER && nextScore <= 0) {
            Integer remainingVotes = dsl.selectCount()
                    .from(TAG_VOTES)
                    .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                    .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                    .fetchOne(0, Integer.class);
            if (remainingVotes == null || remainingVotes == 0) {
                dsl.deleteFrom(TITLE_TAGS)
                        .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                        .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                        .execute();
                return new VoteMutationResult(slug, 0, (short) 0, true, false);
            }
        }

        if (delta != 0) {
            dsl.update(TITLE_TAGS)
                    .set(TITLE_TAGS.VOTE_SCORE, nextScore)
                    .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                    .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                    .execute();
        }

        return new VoteMutationResult(slug, nextScore, vote, false, nextScore < 0);
    }

    @Override
    public void deleteAllVotesByUserAndAdjustScores(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Result<Record3<UUID, UUID, Short>> userVotes = dsl.select(
                        TAG_VOTES.MEDIA_ID,
                        TAG_VOTES.TAG_ID,
                        TAG_VOTES.VOTE
                )
                .from(TAG_VOTES)
                .where(TAG_VOTES.USER_ID.eq(userId.value()))
                .orderBy(TAG_VOTES.MEDIA_ID.asc(), TAG_VOTES.TAG_ID.asc())
                .fetch();

        for (Record3<UUID, UUID, Short> row : userVotes) {
            UUID mediaUuid = row.value1();
            UUID tagUuid = row.value2();
            short vote = row.value3() == null ? 0 : row.value3();

            Record2<Integer, String> locked = dsl.select(TITLE_TAGS.VOTE_SCORE, TITLE_TAGS.ADDED_BY)
                    .from(TITLE_TAGS)
                    .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                    .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                    .forUpdate()
                    .fetchOne();

            dsl.deleteFrom(TAG_VOTES)
                    .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                    .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                    .and(TAG_VOTES.USER_ID.eq(userId.value()))
                    .execute();

            if (locked == null) {
                continue;
            }
            int nextScore = (locked.value1() == null ? 0 : locked.value1()) - vote;
            TagOrigin addedBy = parseOrigin(locked.value2(), TagOrigin.SYSTEM);

            if (addedBy == TagOrigin.USER && nextScore <= 0) {
                Integer remainingVotes = dsl.selectCount()
                        .from(TAG_VOTES)
                        .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                        .and(TAG_VOTES.TAG_ID.eq(tagUuid))
                        .fetchOne(0, Integer.class);
                if (remainingVotes == null || remainingVotes == 0) {
                    dsl.deleteFrom(TITLE_TAGS)
                            .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                            .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                            .execute();
                    continue;
                }
            }

            dsl.update(TITLE_TAGS)
                    .set(TITLE_TAGS.VOTE_SCORE, nextScore)
                    .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                    .and(TITLE_TAGS.TAG_ID.eq(tagUuid))
                    .execute();
        }

        dsl.update(TAGS)
                .set(TAGS.CREATED_BY_USER_ID, (UUID) null)
                .where(TAGS.CREATED_BY_USER_ID.eq(userId.value()))
                .execute();
    }

    @Override
    public AdminModerationPage listModerationQueue(
            TagOrigin optionalOrigin,
            ModerationStatusFilter statusFilter,
            String query,
            int limit,
            int offset
    ) {
        ModerationStatusFilter effectiveStatus = statusFilter == null ? ModerationStatusFilter.ALL : statusFilter;
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String contains = normalized.isEmpty()
                ? null
                : "%" + JooqWatchlistTagRepository.escapeLike(normalized) + "%";

        Condition tagWhere = DSL.trueCondition();
        if (optionalOrigin != null) {
            tagWhere = tagWhere.and(TAGS.SOURCE.eq(optionalOrigin.name()));
        }
        if (contains != null) {
            tagWhere = tagWhere.and(
                    DSL.lower(TAGS.LABEL).like(contains, '\\')
                            .or(DSL.lower(TAGS.SLUG).like(contains, '\\'))
            );
        }
        tagWhere = switch (effectiveStatus) {
            case ALL -> tagWhere;
            case ACTIVE -> tagWhere.and(TAGS.BLOCKED.isFalse());
            case BLOCKED -> tagWhere.and(TAGS.BLOCKED.isTrue());
            case NEGATIVE -> tagWhere.and(DSL.exists(
                    DSL.selectOne()
                            .from(TITLE_TAGS)
                            .where(TITLE_TAGS.TAG_ID.eq(TAGS.ID))
                            .and(TITLE_TAGS.VOTE_SCORE.lt(0))
            ));
        };

        Long totalTagsRaw = dsl.selectCount()
                .from(TAGS)
                .where(tagWhere)
                .fetchOne(0, Long.class);
        long totalTags = totalTagsRaw == null ? 0L : totalTagsRaw;

        Field<Integer> titleCountField = DSL.field(
                DSL.selectCount().from(TITLE_TAGS).where(TITLE_TAGS.TAG_ID.eq(TAGS.ID))
        ).as("title_count");
        Field<Integer> totalScoreField = DSL.coalesce(
                DSL.field(DSL.select(DSL.sum(TITLE_TAGS.VOTE_SCORE).cast(Integer.class))
                        .from(TITLE_TAGS)
                        .where(TITLE_TAGS.TAG_ID.eq(TAGS.ID))),
                0
        ).as("total_vote_score");
        Field<Integer> negativeCountField = DSL.field(
                DSL.selectCount()
                        .from(TITLE_TAGS)
                        .where(TITLE_TAGS.TAG_ID.eq(TAGS.ID))
                        .and(TITLE_TAGS.VOTE_SCORE.lt(0))
        ).as("negative_title_count");
        Field<Integer> watchlistCountField = DSL.field(
                DSL.selectCount().from(WATCHLIST_TAGS).where(WATCHLIST_TAGS.TAG_ID.eq(TAGS.ID))
        ).as("watchlist_count");

        List<AdminCommunityTagSummary> tags = dsl.select(
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TAGS.CURATED,
                        TAGS.BLOCKED,
                        USERS.NAME,
                        titleCountField,
                        totalScoreField,
                        negativeCountField,
                        watchlistCountField
                )
                .from(TAGS)
                .leftJoin(USERS).on(USERS.ID.eq(TAGS.CREATED_BY_USER_ID))
                .where(tagWhere)
                .orderBy(
                        TAGS.BLOCKED.desc(),
                        DSL.when(TAGS.SOURCE.eq(TagOrigin.USER.name()), 0).otherwise(1).asc(),
                        negativeCountField.desc(),
                        titleCountField.desc(),
                        TAGS.LABEL.asc()
                )
                .limit(limit)
                .offset(offset)
                .fetch(r -> new AdminCommunityTagSummary(
                        TagSlug.of(r.get(TAGS.SLUG)),
                        r.get(TAGS.LABEL),
                        TagOrigin.valueOf(r.get(TAGS.SOURCE)),
                        Boolean.TRUE.equals(r.get(TAGS.CURATED)),
                        Boolean.TRUE.equals(r.get(TAGS.BLOCKED)),
                        r.get(USERS.NAME),
                        r.get(titleCountField) == null ? 0 : r.get(titleCountField),
                        r.get(totalScoreField) == null ? 0 : r.get(totalScoreField),
                        r.get(negativeCountField) == null ? 0 : r.get(negativeCountField),
                        r.get(watchlistCountField) == null ? 0 : r.get(watchlistCountField)
                ));

        Condition assignmentWhere = DSL.trueCondition();
        if (optionalOrigin != null) {
            assignmentWhere = assignmentWhere.and(TAGS.SOURCE.eq(optionalOrigin.name()));
        }
        if (contains != null) {
            assignmentWhere = assignmentWhere.and(
                    DSL.lower(TAGS.LABEL).like(contains, '\\')
                            .or(DSL.lower(TAGS.SLUG).like(contains, '\\'))
                            .or(DSL.lower(MEDIA_ITEMS.TITLE).like(contains, '\\'))
            );
        }
        assignmentWhere = switch (effectiveStatus) {
            case ALL -> assignmentWhere.and(
                    TITLE_TAGS.ADDED_BY.eq(TagOrigin.USER.name())
                            .or(TITLE_TAGS.VOTE_SCORE.ne(0))
                            .or(TAGS.BLOCKED.isTrue())
            );
            case ACTIVE -> assignmentWhere.and(TAGS.BLOCKED.isFalse()).and(TITLE_TAGS.VOTE_SCORE.ge(0));
            case BLOCKED -> assignmentWhere.and(TAGS.BLOCKED.isTrue());
            case NEGATIVE -> assignmentWhere.and(TITLE_TAGS.VOTE_SCORE.lt(0));
        };

        Long totalAssignmentsRaw = dsl.selectCount()
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .join(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(TITLE_TAGS.MEDIA_ID))
                .where(assignmentWhere)
                .fetchOne(0, Long.class);
        long totalAssignments = totalAssignmentsRaw == null ? 0L : totalAssignmentsRaw;

        List<AdminTitleTagLink> assignments = dsl.select(
                        TITLE_TAGS.MEDIA_ID,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        TAGS.SLUG,
                        TAGS.LABEL,
                        TAGS.SOURCE,
                        TITLE_TAGS.ADDED_BY,
                        TITLE_TAGS.VOTE_SCORE
                )
                .from(TITLE_TAGS)
                .join(TAGS).on(TAGS.ID.eq(TITLE_TAGS.TAG_ID))
                .join(MEDIA_ITEMS).on(MEDIA_ITEMS.ID.eq(TITLE_TAGS.MEDIA_ID))
                .where(assignmentWhere)
                .orderBy(TITLE_TAGS.VOTE_SCORE.asc(), TITLE_TAGS.CREATED_AT.desc(), MEDIA_ITEMS.TITLE.asc())
                .limit(limit)
                .offset(offset)
                .fetch(r -> new AdminTitleTagLink(
                        new MediaId(r.get(TITLE_TAGS.MEDIA_ID)),
                        r.get(MEDIA_ITEMS.TITLE),
                        r.get(MEDIA_ITEMS.RELEASE_YEAR),
                        TagSlug.of(r.get(TAGS.SLUG)),
                        r.get(TAGS.LABEL),
                        TagOrigin.valueOf(r.get(TAGS.SOURCE)),
                        parseOrigin(r.get(TITLE_TAGS.ADDED_BY), TagOrigin.SYSTEM),
                        r.get(TITLE_TAGS.VOTE_SCORE) == null ? 0 : r.get(TITLE_TAGS.VOTE_SCORE)
                ));

        return new AdminModerationPage(tags, totalTags, assignments, totalAssignments);
    }

    @Override
    public boolean unlinkTagFromTitle(MediaId mediaId, TagSlug slug) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(slug, "slug must not be null");
        UUID tagId = dsl.select(TAGS.ID)
                .from(TAGS)
                .where(TAGS.SLUG.eq(slug.value()))
                .fetchOne(TAGS.ID);
        if (tagId == null) {
            return false;
        }
        dsl.deleteFrom(TAG_VOTES)
                .where(TAG_VOTES.MEDIA_ID.eq(mediaId.value()))
                .and(TAG_VOTES.TAG_ID.eq(tagId))
                .execute();
        int removed = dsl.deleteFrom(TITLE_TAGS)
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaId.value()))
                .and(TITLE_TAGS.TAG_ID.eq(tagId))
                .execute();
        return removed > 0;
    }

    @Override
    public Tag setTagBlocked(TagSlug slug, boolean blocked) {
        Objects.requireNonNull(slug, "slug must not be null");
        int updated;
        if (blocked) {
            updated = dsl.update(TAGS)
                    .set(TAGS.BLOCKED, true)
                    .set(TAGS.CURATED, false)
                    .where(TAGS.SLUG.eq(slug.value()))
                    .execute();
        } else {
            updated = dsl.update(TAGS)
                    .set(TAGS.BLOCKED, false)
                    .where(TAGS.SLUG.eq(slug.value()))
                    .execute();
        }
        if (updated == 0) {
            throw new ResourceNotFoundException("Tag not found: " + slug.value());
        }
        return findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + slug.value()));
    }

    @Override
    public void deleteTagGlobally(TagSlug slug) {
        Objects.requireNonNull(slug, "slug must not be null");
        Record locked = dsl.select(TAGS.ID, TAGS.CURATED)
                .from(TAGS)
                .where(TAGS.SLUG.eq(slug.value()))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            throw new ResourceNotFoundException("Tag not found: " + slug.value());
        }
        if (Boolean.TRUE.equals(locked.get(TAGS.CURATED))) {
            throw new IllegalArgumentException("Curated tags must be uncurated before deletion");
        }
        UUID tagId = locked.get(TAGS.ID);
        dsl.deleteFrom(TAG_VOTES).where(TAG_VOTES.TAG_ID.eq(tagId)).execute();
        dsl.deleteFrom(TITLE_TAGS).where(TITLE_TAGS.TAG_ID.eq(tagId)).execute();
        dsl.deleteFrom(WATCHLIST_TAG_LINKS)
                .where(WATCHLIST_TAG_LINKS.PARENT_TAG_ID.eq(tagId)
                        .or(WATCHLIST_TAG_LINKS.CHILD_TAG_ID.eq(tagId)))
                .execute();
        dsl.deleteFrom(WATCHLIST_TAGS).where(WATCHLIST_TAGS.TAG_ID.eq(tagId)).execute();
        dsl.deleteFrom(TAGS).where(TAGS.ID.eq(tagId)).execute();
    }

    @Override
    public MergeTagsResult mergeTags(TagSlug sourceSlug, TagSlug targetSlug) {
        Objects.requireNonNull(sourceSlug, "sourceSlug must not be null");
        Objects.requireNonNull(targetSlug, "targetSlug must not be null");
        if (sourceSlug.equals(targetSlug)) {
            throw new IllegalArgumentException("Source and target tags must be different");
        }

        List<String> orderedSlugs = new ArrayList<>(2);
        orderedSlugs.add(sourceSlug.value());
        orderedSlugs.add(targetSlug.value());
        orderedSlugs.sort(Comparator.naturalOrder());

        Map<String, Tag> lockedBySlug = new LinkedHashMap<>();
        for (String slugVal : orderedSlugs) {
            Record row = dsl.select(
                            TAGS.ID,
                            TAGS.SLUG,
                            TAGS.LABEL,
                            TAGS.SOURCE,
                            TAGS.TMDB_KEYWORD_ID,
                            TAGS.CURATED,
                            TAGS.BLOCKED
                    )
                    .from(TAGS)
                    .where(TAGS.SLUG.eq(slugVal))
                    .forUpdate()
                    .fetchOne();
            if (row != null) {
                lockedBySlug.put(slugVal, JooqWatchlistTagRepository.mapTag(row));
            }
        }

        Tag source = lockedBySlug.get(sourceSlug.value());
        if (source == null) {
            throw new ResourceNotFoundException("Source tag not found: " + sourceSlug.value());
        }
        Tag target = lockedBySlug.get(targetSlug.value());
        if (target == null) {
            throw new ResourceNotFoundException("Target tag not found: " + targetSlug.value());
        }
        if (target.blocked()) {
            throw new IllegalArgumentException("Cannot merge into a blocked tag");
        }

        UUID sourceId = source.id().value();
        UUID targetId = target.id().value();

        Result<Record3<UUID, String, OffsetDateTime>> sourceTitleRows = dsl.select(
                        TITLE_TAGS.MEDIA_ID,
                        TITLE_TAGS.ADDED_BY,
                        TITLE_TAGS.CREATED_AT
                )
                .from(TITLE_TAGS)
                .where(TITLE_TAGS.TAG_ID.eq(sourceId))
                .fetch();

        Set<UUID> affectedMediaIds = new LinkedHashSet<>();
        int movedTitleLinks = 0;
        for (Record3<UUID, String, OffsetDateTime> row : sourceTitleRows) {
            UUID mediaUuid = row.value1();
            String sourceAddedBy = row.value2() == null ? TagOrigin.SYSTEM.name() : row.value2();
            OffsetDateTime createdAt = row.value3() == null ? Instant.now().atOffset(ZoneOffset.UTC) : row.value3();
            affectedMediaIds.add(mediaUuid);

            int inserted = dsl.insertInto(TITLE_TAGS)
                    .set(TITLE_TAGS.MEDIA_ID, mediaUuid)
                    .set(TITLE_TAGS.TAG_ID, targetId)
                    .set(TITLE_TAGS.VOTE_SCORE, 0)
                    .set(TITLE_TAGS.ADDED_BY, sourceAddedBy)
                    .set(TITLE_TAGS.CREATED_AT, createdAt)
                    .onConflict(TITLE_TAGS.MEDIA_ID, TITLE_TAGS.TAG_ID)
                    .doNothing()
                    .execute();
            if (inserted > 0) {
                movedTitleLinks++;
            } else if (TagOrigin.SYSTEM.name().equals(sourceAddedBy)) {
                dsl.update(TITLE_TAGS)
                        .set(TITLE_TAGS.ADDED_BY, TagOrigin.SYSTEM.name())
                        .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                        .and(TITLE_TAGS.TAG_ID.eq(targetId))
                        .execute();
            }
        }

        Result<Record4<UUID, UUID, Short, OffsetDateTime>> sourceVotes = dsl.select(
                        TAG_VOTES.MEDIA_ID,
                        TAG_VOTES.USER_ID,
                        TAG_VOTES.VOTE,
                        TAG_VOTES.CREATED_AT
                )
                .from(TAG_VOTES)
                .where(TAG_VOTES.TAG_ID.eq(sourceId))
                .fetch();

        int movedVotes = 0;
        for (Record4<UUID, UUID, Short, OffsetDateTime> voteRow : sourceVotes) {
            UUID mediaUuid = voteRow.value1();
            UUID voterId = voteRow.value2();
            short voteVal = voteRow.value3();
            OffsetDateTime votedAt = voteRow.value4() == null ? Instant.now().atOffset(ZoneOffset.UTC) : voteRow.value4();
            affectedMediaIds.add(mediaUuid);

            int inserted = dsl.insertInto(TAG_VOTES)
                    .set(TAG_VOTES.MEDIA_ID, mediaUuid)
                    .set(TAG_VOTES.TAG_ID, targetId)
                    .set(TAG_VOTES.USER_ID, voterId)
                    .set(TAG_VOTES.VOTE, voteVal)
                    .set(TAG_VOTES.CREATED_AT, votedAt)
                    .onConflict(TAG_VOTES.MEDIA_ID, TAG_VOTES.TAG_ID, TAG_VOTES.USER_ID)
                    .doNothing()
                    .execute();
            if (inserted > 0) {
                movedVotes++;
            }
        }

        dsl.deleteFrom(TAG_VOTES).where(TAG_VOTES.TAG_ID.eq(sourceId)).execute();
        dsl.deleteFrom(TITLE_TAGS).where(TITLE_TAGS.TAG_ID.eq(sourceId)).execute();

        for (UUID mediaUuid : affectedMediaIds) {
            Integer recomputed = dsl.select(DSL.coalesce(DSL.sum(TAG_VOTES.VOTE).cast(Integer.class), 0))
                    .from(TAG_VOTES)
                    .where(TAG_VOTES.MEDIA_ID.eq(mediaUuid))
                    .and(TAG_VOTES.TAG_ID.eq(targetId))
                    .fetchOne(0, Integer.class);
            dsl.update(TITLE_TAGS)
                    .set(TITLE_TAGS.VOTE_SCORE, recomputed == null ? 0 : recomputed)
                    .where(TITLE_TAGS.MEDIA_ID.eq(mediaUuid))
                    .and(TITLE_TAGS.TAG_ID.eq(targetId))
                    .execute();
        }

        List<UUID> sourceWatchlistIds = dsl.select(WATCHLIST_TAGS.WATCHLIST_ID)
                .from(WATCHLIST_TAGS)
                .where(WATCHLIST_TAGS.TAG_ID.eq(sourceId))
                .fetch(WATCHLIST_TAGS.WATCHLIST_ID);

        int movedWatchlistLinks = 0;
        for (UUID watchlistId : sourceWatchlistIds) {
            int inserted = dsl.insertInto(WATCHLIST_TAGS)
                    .set(WATCHLIST_TAGS.WATCHLIST_ID, watchlistId)
                    .set(WATCHLIST_TAGS.TAG_ID, targetId)
                    .onConflict(WATCHLIST_TAGS.WATCHLIST_ID, WATCHLIST_TAGS.TAG_ID)
                    .doNothing()
                    .execute();
            if (inserted > 0) {
                movedWatchlistLinks++;
            }
        }

        Result<Record3<UUID, UUID, UUID>> tagLinks = dsl.select(
                        WATCHLIST_TAG_LINKS.WATCHLIST_ID,
                        WATCHLIST_TAG_LINKS.PARENT_TAG_ID,
                        WATCHLIST_TAG_LINKS.CHILD_TAG_ID
                )
                .from(WATCHLIST_TAG_LINKS)
                .where(WATCHLIST_TAG_LINKS.PARENT_TAG_ID.eq(sourceId)
                        .or(WATCHLIST_TAG_LINKS.CHILD_TAG_ID.eq(sourceId)))
                .fetch();

        dsl.deleteFrom(WATCHLIST_TAG_LINKS)
                .where(WATCHLIST_TAG_LINKS.PARENT_TAG_ID.eq(sourceId)
                        .or(WATCHLIST_TAG_LINKS.CHILD_TAG_ID.eq(sourceId)))
                .execute();

        for (Record3<UUID, UUID, UUID> link : tagLinks) {
            UUID watchlistId = link.value1();
            UUID nextParent = sourceId.equals(link.value2()) ? targetId : link.value2();
            UUID nextChild = sourceId.equals(link.value3()) ? targetId : link.value3();
            if (!nextParent.equals(nextChild)) {
                dsl.insertInto(WATCHLIST_TAG_LINKS)
                        .set(WATCHLIST_TAG_LINKS.WATCHLIST_ID, watchlistId)
                        .set(WATCHLIST_TAG_LINKS.PARENT_TAG_ID, nextParent)
                        .set(WATCHLIST_TAG_LINKS.CHILD_TAG_ID, nextChild)
                        .onConflictDoNothing()
                        .execute();
            }
        }

        dsl.deleteFrom(WATCHLIST_TAGS).where(WATCHLIST_TAGS.TAG_ID.eq(sourceId)).execute();

        if (source.curated() && !target.curated()) {
            dsl.update(TAGS)
                    .set(TAGS.CURATED, true)
                    .where(TAGS.ID.eq(targetId))
                    .execute();
        }
        dsl.deleteFrom(TAGS).where(TAGS.ID.eq(sourceId)).execute();

        return new MergeTagsResult(sourceSlug, targetSlug, movedTitleLinks, movedVotes, movedWatchlistLinks);
    }

    private static CommunityTag mapCommunityTag(Record r) {
        Tag tag = JooqWatchlistTagRepository.mapTag(r);
        Integer score = r.get(TITLE_TAGS.VOTE_SCORE);
        TagOrigin addedBy = parseOrigin(r.get(TITLE_TAGS.ADDED_BY), tag.origin());
        return new CommunityTag(tag, score == null ? 0 : score, addedBy);
    }

    private static TagSearchOption mapSearchOption(Record r) {
        Integer usage = r.get("usage_count", Integer.class);
        return new TagSearchOption(
                TagSlug.of(r.get(TAGS.SLUG)),
                r.get(TAGS.LABEL),
                TagOrigin.valueOf(r.get(TAGS.SOURCE)),
                Boolean.TRUE.equals(r.get(TAGS.CURATED)),
                usage == null ? 0 : usage
        );
    }

    private static TagOrigin parseOrigin(String raw, TagOrigin fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return TagOrigin.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
