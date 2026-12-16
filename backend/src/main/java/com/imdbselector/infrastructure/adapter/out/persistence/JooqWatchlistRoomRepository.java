package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistCommentsRecord;
import com.imdbselector.infrastructure.jooq.tables.records.WatchlistSuggestionsRecord;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record2;
import org.jooq.Record4;
import org.jooq.impl.DSL;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_COMMENTS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_SUGGESTIONS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_SUGGESTION_VOTES;

public final class JooqWatchlistRoomRepository implements WatchlistRoomRepository {
    private final DSLContext dsl;

    public JooqWatchlistRoomRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public List<WatchlistSuggestion> findSuggestionsByWatchlist(
            WatchlistId watchlistId,
            SuggestionStatus statusFilter,
            int limit,
            int offset
    ) {
        Condition condition = WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value());
        if (statusFilter != null) {
            condition = condition.and(WATCHLIST_SUGGESTIONS.STATUS.eq(statusFilter.name()));
        }
        Field<Integer> statusRank = DSL.case_()
                .when(WATCHLIST_SUGGESTIONS.STATUS.eq(SuggestionStatus.PENDING.name()), 0)
                .when(WATCHLIST_SUGGESTIONS.STATUS.eq(SuggestionStatus.ACCEPTED.name()), 1)
                .otherwise(2);
        return dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(condition)
                .orderBy(statusRank.asc(), WATCHLIST_SUGGESTIONS.VOTE_COUNT.desc(), WATCHLIST_SUGGESTIONS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapSuggestion)
                .toList();
    }

    @Override
    public int countSuggestionsByWatchlist(WatchlistId watchlistId, SuggestionStatus statusFilter) {
        Condition condition = WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value());
        if (statusFilter != null) {
            condition = condition.and(WATCHLIST_SUGGESTIONS.STATUS.eq(statusFilter.name()));
        }
        Integer count = dsl.selectCount()
                .from(WATCHLIST_SUGGESTIONS)
                .where(condition)
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public Map<WatchlistId, Integer> countPendingSuggestionsByWatchlists(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = watchlistIds.stream()
                .filter(Objects::nonNull)
                .map(WatchlistId::value)
                .distinct()
                .toList();
        if (rawIds.isEmpty()) {
            return Map.of();
        }
        Field<Integer> countField = DSL.count().as("pending_count");
        List<Record2<UUID, Integer>> rows = dsl.select(WATCHLIST_SUGGESTIONS.WATCHLIST_ID, countField)
                .from(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.in(rawIds))
                .and(WATCHLIST_SUGGESTIONS.STATUS.eq(SuggestionStatus.PENDING.name()))
                .groupBy(WATCHLIST_SUGGESTIONS.WATCHLIST_ID)
                .fetch();
        Map<WatchlistId, Integer> result = new HashMap<>();
        for (Record2<UUID, Integer> row : rows) {
            result.put(new WatchlistId(row.value1()), row.value2() == null ? 0 : row.value2());
        }
        return result;
    }

    @Override
    public int countPendingSuggestionsByUserAndWatchlist(UserId authorUserId, WatchlistId watchlistId) {
        Integer count = dsl.selectCount()
                .from(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value()))
                .and(WATCHLIST_SUGGESTIONS.AUTHOR_USER_ID.eq(authorUserId.value()))
                .and(WATCHLIST_SUGGESTIONS.STATUS.eq(SuggestionStatus.PENDING.name()))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public boolean existsPendingSuggestion(WatchlistId watchlistId, MediaId mediaId) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(WATCHLIST_SUGGESTIONS)
                        .where(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value()))
                        .and(WATCHLIST_SUGGESTIONS.MEDIA_ID.eq(mediaId.value()))
                        .and(WATCHLIST_SUGGESTIONS.STATUS.eq(SuggestionStatus.PENDING.name()))
        );
    }

    @Override
    public Optional<WatchlistSuggestion> findSuggestionById(WatchlistSuggestionId id) {
        WatchlistSuggestionsRecord record = dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.ID.eq(id.value()))
                .fetchOne();
        return Optional.ofNullable(record).map(JooqWatchlistRoomRepository::mapSuggestion);
    }

    @Override
    public WatchlistSuggestion saveSuggestion(WatchlistSuggestion suggestion) {
        OffsetDateTime created = suggestion.createdAt().atOffset(ZoneOffset.UTC);
        OffsetDateTime resolved = suggestion.resolvedAt() == null
                ? null
                : suggestion.resolvedAt().atOffset(ZoneOffset.UTC);
        UUID resolvedBy = suggestion.resolvedByUserId() == null ? null : suggestion.resolvedByUserId().value();
        String noteValue = suggestion.note() == null ? null : suggestion.note().value();

        dsl.insertInto(WATCHLIST_SUGGESTIONS)
                .set(WATCHLIST_SUGGESTIONS.ID, suggestion.id().value())
                .set(WATCHLIST_SUGGESTIONS.WATCHLIST_ID, suggestion.watchlistId().value())
                .set(WATCHLIST_SUGGESTIONS.MEDIA_ID, suggestion.mediaId().value())
                .set(WATCHLIST_SUGGESTIONS.AUTHOR_USER_ID, suggestion.authorUserId().value())
                .set(WATCHLIST_SUGGESTIONS.NOTE, noteValue)
                .set(WATCHLIST_SUGGESTIONS.STATUS, suggestion.status().name())
                .set(WATCHLIST_SUGGESTIONS.VOTE_COUNT, suggestion.voteCount())
                .set(WATCHLIST_SUGGESTIONS.RESOLVED_BY_USER_ID, resolvedBy)
                .set(WATCHLIST_SUGGESTIONS.RESOLVED_AT, resolved)
                .set(WATCHLIST_SUGGESTIONS.CREATED_AT, created)
                .onConflict(WATCHLIST_SUGGESTIONS.ID)
                .doUpdate()
                .set(WATCHLIST_SUGGESTIONS.STATUS, suggestion.status().name())
                .set(WATCHLIST_SUGGESTIONS.VOTE_COUNT, suggestion.voteCount())
                .set(WATCHLIST_SUGGESTIONS.RESOLVED_BY_USER_ID, resolvedBy)
                .set(WATCHLIST_SUGGESTIONS.RESOLVED_AT, resolved)
                .execute();
        return suggestion;
    }

    @Override
    public void deleteSuggestion(WatchlistSuggestionId id) {
        dsl.deleteFrom(WATCHLIST_SUGGESTION_VOTES)
                .where(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID.eq(id.value()))
                .execute();
        dsl.deleteFrom(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.ID.eq(id.value()))
                .execute();
    }

    @Override
    public List<WatchlistSuggestion> findSuggestionsByAuthor(UserId authorUserId, int limit, int offset) {
        return dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.AUTHOR_USER_ID.eq(authorUserId.value()))
                .orderBy(WATCHLIST_SUGGESTIONS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapSuggestion)
                .toList();
    }

    @Override
    public List<WatchlistSuggestion> findRecentSuggestionsForAdmin(
            WatchlistId optionalWatchlistId,
            SuggestionStatus optionalStatus,
            int limit,
            int offset
    ) {
        Condition condition = DSL.trueCondition();
        if (optionalWatchlistId != null) {
            condition = condition.and(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(optionalWatchlistId.value()));
        }
        if (optionalStatus != null) {
            condition = condition.and(WATCHLIST_SUGGESTIONS.STATUS.eq(optionalStatus.name()));
        }
        return dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(condition)
                .orderBy(WATCHLIST_SUGGESTIONS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapSuggestion)
                .toList();
    }

    @Override
    public Set<WatchlistSuggestionId> findVotedSuggestionIds(UserId userId, Collection<WatchlistSuggestionId> suggestionIds) {
        if (userId == null || suggestionIds == null || suggestionIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> rawIds = suggestionIds.stream()
                .filter(Objects::nonNull)
                .map(WatchlistSuggestionId::value)
                .distinct()
                .toList();
        if (rawIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> voted = dsl.select(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID)
                .from(WATCHLIST_SUGGESTION_VOTES)
                .where(WATCHLIST_SUGGESTION_VOTES.USER_ID.eq(userId.value()))
                .and(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID.in(rawIds))
                .fetch(r -> r.value1());
        Set<WatchlistSuggestionId> result = new HashSet<>(voted.size());
        for (UUID uuid : voted) {
            result.add(new WatchlistSuggestionId(uuid));
        }
        return result;
    }

    @Override
    public List<UserSuggestionVoteRecord> findVotesByUser(UserId userId, int limit, int offset) {
        List<Record4<UUID, UUID, UUID, OffsetDateTime>> rows = dsl.select(
                        WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID,
                        WATCHLIST_SUGGESTIONS.WATCHLIST_ID,
                        WATCHLIST_SUGGESTIONS.MEDIA_ID,
                        WATCHLIST_SUGGESTION_VOTES.VOTED_AT
                )
                .from(WATCHLIST_SUGGESTION_VOTES)
                .join(WATCHLIST_SUGGESTIONS)
                .on(WATCHLIST_SUGGESTIONS.ID.eq(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID))
                .where(WATCHLIST_SUGGESTION_VOTES.USER_ID.eq(userId.value()))
                .orderBy(WATCHLIST_SUGGESTION_VOTES.VOTED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch();
        return rows.stream()
                .map(row -> new UserSuggestionVoteRecord(
                        new WatchlistSuggestionId(row.value1()),
                        new WatchlistId(row.value2()),
                        new MediaId(row.value3()),
                        row.value4().toInstant()
                ))
                .toList();
    }

    @Override
    public VoteToggleResult toggleVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now) {
        WatchlistSuggestionsRecord locked = dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.ID.eq(suggestionId.value()))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            throw new ResourceNotFoundException("Suggestion not found: " + suggestionId.value());
        }
        int deleted = dsl.deleteFrom(WATCHLIST_SUGGESTION_VOTES)
                .where(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID.eq(suggestionId.value()))
                .and(WATCHLIST_SUGGESTION_VOTES.USER_ID.eq(userId.value()))
                .execute();
        int currentCount = locked.getVoteCount() == null ? 0 : locked.getVoteCount();
        int nextCount;
        boolean voted;
        if (deleted > 0) {
            nextCount = Math.max(0, currentCount - 1);
            voted = false;
        } else {
            dsl.insertInto(WATCHLIST_SUGGESTION_VOTES)
                    .set(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID, suggestionId.value())
                    .set(WATCHLIST_SUGGESTION_VOTES.USER_ID, userId.value())
                    .set(WATCHLIST_SUGGESTION_VOTES.VOTED_AT, now.atOffset(ZoneOffset.UTC))
                    .execute();
            nextCount = currentCount + 1;
            voted = true;
        }
        dsl.update(WATCHLIST_SUGGESTIONS)
                .set(WATCHLIST_SUGGESTIONS.VOTE_COUNT, nextCount)
                .where(WATCHLIST_SUGGESTIONS.ID.eq(suggestionId.value()))
                .execute();
        return new VoteToggleResult(voted, nextCount);
    }

    @Override
    public boolean ensureVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now) {
        WatchlistSuggestionsRecord locked = dsl.selectFrom(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.ID.eq(suggestionId.value()))
                .forUpdate()
                .fetchOne();
        if (locked == null) {
            return false;
        }
        int inserted = dsl.insertInto(WATCHLIST_SUGGESTION_VOTES)
                .set(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID, suggestionId.value())
                .set(WATCHLIST_SUGGESTION_VOTES.USER_ID, userId.value())
                .set(WATCHLIST_SUGGESTION_VOTES.VOTED_AT, now.atOffset(ZoneOffset.UTC))
                .onConflictDoNothing()
                .execute();
        if (inserted > 0) {
            int currentCount = locked.getVoteCount() == null ? 0 : locked.getVoteCount();
            dsl.update(WATCHLIST_SUGGESTIONS)
                    .set(WATCHLIST_SUGGESTIONS.VOTE_COUNT, currentCount + 1)
                    .where(WATCHLIST_SUGGESTIONS.ID.eq(suggestionId.value()))
                    .execute();
            return true;
        }
        return false;
    }

    @Override
    public List<WatchlistComment> findCommentsByWatchlist(WatchlistId watchlistId, int limit, int offset) {
        return dsl.selectFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.WATCHLIST_ID.eq(watchlistId.value()))
                .orderBy(WATCHLIST_COMMENTS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapComment)
                .toList();
    }

    @Override
    public int countCommentsByWatchlist(WatchlistId watchlistId) {
        Integer count = dsl.selectCount()
                .from(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.WATCHLIST_ID.eq(watchlistId.value()))
                .fetchOne(0, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public boolean existsCommentByAuthorAndBody(WatchlistId watchlistId, UserId authorUserId, String body) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(WATCHLIST_COMMENTS)
                        .where(WATCHLIST_COMMENTS.WATCHLIST_ID.eq(watchlistId.value()))
                        .and(WATCHLIST_COMMENTS.AUTHOR_USER_ID.eq(authorUserId.value()))
                        .and(WATCHLIST_COMMENTS.BODY.eq(body))
        );
    }

    @Override
    public Optional<WatchlistComment> findCommentById(WatchlistCommentId id) {
        WatchlistCommentsRecord record = dsl.selectFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.ID.eq(id.value()))
                .fetchOne();
        return Optional.ofNullable(record).map(JooqWatchlistRoomRepository::mapComment);
    }

    @Override
    public WatchlistComment saveComment(WatchlistComment comment) {
        OffsetDateTime created = comment.createdAt().atOffset(ZoneOffset.UTC);
        OffsetDateTime updated = comment.updatedAt().atOffset(ZoneOffset.UTC);
        dsl.insertInto(WATCHLIST_COMMENTS)
                .set(WATCHLIST_COMMENTS.ID, comment.id().value())
                .set(WATCHLIST_COMMENTS.WATCHLIST_ID, comment.watchlistId().value())
                .set(WATCHLIST_COMMENTS.AUTHOR_USER_ID, comment.authorUserId().value())
                .set(WATCHLIST_COMMENTS.BODY, comment.body().value())
                .set(WATCHLIST_COMMENTS.CREATED_AT, created)
                .set(WATCHLIST_COMMENTS.UPDATED_AT, updated)
                .onConflict(WATCHLIST_COMMENTS.ID)
                .doUpdate()
                .set(WATCHLIST_COMMENTS.BODY, comment.body().value())
                .set(WATCHLIST_COMMENTS.UPDATED_AT, updated)
                .execute();
        return comment;
    }

    @Override
    public void deleteComment(WatchlistCommentId id) {
        dsl.deleteFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.ID.eq(id.value()))
                .execute();
    }

    @Override
    public List<WatchlistComment> findCommentsByAuthor(UserId authorUserId, int limit, int offset) {
        return dsl.selectFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.AUTHOR_USER_ID.eq(authorUserId.value()))
                .orderBy(WATCHLIST_COMMENTS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapComment)
                .toList();
    }

    @Override
    public List<WatchlistComment> findRecentCommentsForAdmin(WatchlistId optionalWatchlistId, int limit, int offset) {
        Condition condition = DSL.trueCondition();
        if (optionalWatchlistId != null) {
            condition = condition.and(WATCHLIST_COMMENTS.WATCHLIST_ID.eq(optionalWatchlistId.value()));
        }
        return dsl.selectFrom(WATCHLIST_COMMENTS)
                .where(condition)
                .orderBy(WATCHLIST_COMMENTS.CREATED_AT.desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .stream()
                .map(JooqWatchlistRoomRepository::mapComment)
                .toList();
    }

    @Override
    public void deleteAllByWatchlistId(WatchlistId watchlistId) {
        List<UUID> suggestionIds = dsl.select(WATCHLIST_SUGGESTIONS.ID)
                .from(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value()))
                .fetch(r -> r.value1());
        if (!suggestionIds.isEmpty()) {
            dsl.deleteFrom(WATCHLIST_SUGGESTION_VOTES)
                    .where(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID.in(suggestionIds))
                    .execute();
            dsl.deleteFrom(WATCHLIST_SUGGESTIONS)
                    .where(WATCHLIST_SUGGESTIONS.WATCHLIST_ID.eq(watchlistId.value()))
                    .execute();
        }
        dsl.deleteFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }

    @Override
    public void deleteAllByUserAndAdjustVoteCounts(UserId userId) {
        List<UUID> votedSuggestionIds = dsl.select(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID)
                .from(WATCHLIST_SUGGESTION_VOTES)
                .where(WATCHLIST_SUGGESTION_VOTES.USER_ID.eq(userId.value()))
                .fetch(r -> r.value1());
        if (!votedSuggestionIds.isEmpty()) {
            dsl.deleteFrom(WATCHLIST_SUGGESTION_VOTES)
                    .where(WATCHLIST_SUGGESTION_VOTES.USER_ID.eq(userId.value()))
                    .execute();
            dsl.update(WATCHLIST_SUGGESTIONS)
                    .set(
                            WATCHLIST_SUGGESTIONS.VOTE_COUNT,
                            DSL.greatest(DSL.inline(0), WATCHLIST_SUGGESTIONS.VOTE_COUNT.minus(1))
                    )
                    .where(WATCHLIST_SUGGESTIONS.ID.in(votedSuggestionIds))
                    .execute();
        }

        dsl.update(WATCHLIST_SUGGESTIONS)
                .setNull(WATCHLIST_SUGGESTIONS.RESOLVED_BY_USER_ID)
                .where(WATCHLIST_SUGGESTIONS.RESOLVED_BY_USER_ID.eq(userId.value()))
                .execute();

        List<UUID> authoredSuggestionIds = dsl.select(WATCHLIST_SUGGESTIONS.ID)
                .from(WATCHLIST_SUGGESTIONS)
                .where(WATCHLIST_SUGGESTIONS.AUTHOR_USER_ID.eq(userId.value()))
                .fetch(r -> r.value1());
        if (!authoredSuggestionIds.isEmpty()) {
            dsl.deleteFrom(WATCHLIST_SUGGESTION_VOTES)
                    .where(WATCHLIST_SUGGESTION_VOTES.SUGGESTION_ID.in(authoredSuggestionIds))
                    .execute();
            dsl.deleteFrom(WATCHLIST_SUGGESTIONS)
                    .where(WATCHLIST_SUGGESTIONS.ID.in(authoredSuggestionIds))
                    .execute();
        }

        dsl.deleteFrom(WATCHLIST_COMMENTS)
                .where(WATCHLIST_COMMENTS.AUTHOR_USER_ID.eq(userId.value()))
                .execute();
    }

    private static WatchlistSuggestion mapSuggestion(WatchlistSuggestionsRecord r) {
        UUID resolvedBy = r.getResolvedByUserId();
        OffsetDateTime resolvedAt = r.getResolvedAt();
        return new WatchlistSuggestion(
                new WatchlistSuggestionId(r.getId()),
                new WatchlistId(r.getWatchlistId()),
                new MediaId(r.getMediaId()),
                new UserId(r.getAuthorUserId()),
                SuggestionNote.ofNullable(r.getNote()),
                SuggestionStatus.valueOf(r.getStatus()),
                r.getVoteCount() == null ? 0 : r.getVoteCount(),
                resolvedBy == null ? null : new UserId(resolvedBy),
                resolvedAt == null ? null : resolvedAt.toInstant(),
                r.getCreatedAt().toInstant()
        );
    }

    private static WatchlistComment mapComment(WatchlistCommentsRecord r) {
        return new WatchlistComment(
                new WatchlistCommentId(r.getId()),
                new WatchlistId(r.getWatchlistId()),
                new UserId(r.getAuthorUserId()),
                new RoomCommentBody(r.getBody()),
                r.getCreatedAt().toInstant(),
                r.getUpdatedAt().toInstant()
        );
    }
}
