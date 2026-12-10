package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;
import org.jooq.DSLContext;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TAG_VOTES;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;

public final class JooqUserTagVoteRepository implements UserTagVoteRepository {
    private final DSLContext dsl;

    public JooqUserTagVoteRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public List<UserTagVote> findByUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return dsl.select(TAG_VOTES.MEDIA_ID, TAGS.SLUG, TAG_VOTES.VOTE)
                .from(TAG_VOTES)
                .innerJoin(TAGS).on(TAGS.ID.eq(TAG_VOTES.TAG_ID))
                .where(TAG_VOTES.USER_ID.eq(userId.value()))
                .orderBy(TAGS.SLUG.asc(), TAG_VOTES.MEDIA_ID.asc())
                .fetch(record -> new UserTagVote(
                        new MediaId(record.get(TAG_VOTES.MEDIA_ID)),
                        TagSlug.of(record.get(TAGS.SLUG)),
                        record.get(TAG_VOTES.VOTE)
                ));
    }

    @Override
    public void upsertVote(UserId userId, MediaId mediaId, TagSlug tagSlug, short vote) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(tagSlug, "tagSlug must not be null");
        if (vote != 1 && vote != -1) {
            throw new IllegalArgumentException("vote must be 1 or -1");
        }

        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            UUID tagId = tx.select(TAGS.ID)
                    .from(TAGS)
                    .where(TAGS.SLUG.eq(tagSlug.value()))
                    .fetchOne(TAGS.ID);
            if (tagId == null) {
                UUID generatedTagId = UUID.randomUUID();
                tx.insertInto(TAGS)
                        .set(TAGS.ID, generatedTagId)
                        .set(TAGS.SLUG, tagSlug.value())
                        .set(TAGS.LABEL, defaultLabelFromSlug(tagSlug.value()))
                        .set(TAGS.SOURCE, TagOrigin.USER.name())
                        .set(TAGS.TMDB_KEYWORD_ID, (Long) null)
                        .set(TAGS.CURATED, false)
                        .onConflict(TAGS.SLUG)
                        .doNothing()
                        .execute();
                tagId = tx.select(TAGS.ID)
                        .from(TAGS)
                        .where(TAGS.SLUG.eq(tagSlug.value()))
                        .fetchOne(TAGS.ID);
            }
            if (tagId == null) {
                throw new IllegalStateException("Failed to resolve tag id for slug: " + tagSlug.value());
            }

            tx.insertInto(TITLE_TAGS)
                    .set(TITLE_TAGS.MEDIA_ID, mediaId.value())
                    .set(TITLE_TAGS.TAG_ID, tagId)
                    .set(TITLE_TAGS.VOTE_SCORE, 0)
                    .onConflict(TITLE_TAGS.MEDIA_ID, TITLE_TAGS.TAG_ID)
                    .doNothing()
                    .execute();

            Short existingVote = tx.select(TAG_VOTES.VOTE)
                    .from(TAG_VOTES)
                    .where(TAG_VOTES.MEDIA_ID.eq(mediaId.value())
                            .and(TAG_VOTES.TAG_ID.eq(tagId))
                            .and(TAG_VOTES.USER_ID.eq(userId.value())))
                    .fetchOne(TAG_VOTES.VOTE);

            int delta = existingVote == null ? vote : vote - existingVote;

            tx.insertInto(TAG_VOTES)
                    .set(TAG_VOTES.MEDIA_ID, mediaId.value())
                    .set(TAG_VOTES.TAG_ID, tagId)
                    .set(TAG_VOTES.USER_ID, userId.value())
                    .set(TAG_VOTES.VOTE, vote)
                    .onConflict(TAG_VOTES.MEDIA_ID, TAG_VOTES.TAG_ID, TAG_VOTES.USER_ID)
                    .doUpdate()
                    .set(TAG_VOTES.VOTE, vote)
                    .execute();

            if (delta != 0) {
                tx.update(TITLE_TAGS)
                        .set(TITLE_TAGS.VOTE_SCORE, TITLE_TAGS.VOTE_SCORE.plus(delta))
                        .where(TITLE_TAGS.MEDIA_ID.eq(mediaId.value())
                                .and(TITLE_TAGS.TAG_ID.eq(tagId)))
                        .execute();
            }
        });
    }

    private static String defaultLabelFromSlug(String slug) {
        String[] parts = slug.split("-");
        StringBuilder sb = new StringBuilder(slug.length());
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.isEmpty() ? slug : sb.toString();
    }
}
