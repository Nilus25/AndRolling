package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Query;
import org.jooq.Record;
import org.jooq.impl.DSL;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_TAG_LINKS;

public final class JooqWatchlistTagRepository implements WatchlistTagRepository {
    private final DSLContext dsl;

    public JooqWatchlistTagRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Map<WatchlistId, List<Tag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = watchlistIds.stream().map(WatchlistId::value).toList();
        Map<WatchlistId, List<Tag>> grouped = new LinkedHashMap<>();
        dsl.select(WATCHLIST_TAGS.WATCHLIST_ID, TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED)
                .from(WATCHLIST_TAGS)
                .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                .where(WATCHLIST_TAGS.WATCHLIST_ID.in(rawIds))
                .orderBy(TAGS.LABEL.asc())
                .fetch()
                .forEach(r -> {
                    WatchlistId id = new WatchlistId(r.get(WATCHLIST_TAGS.WATCHLIST_ID));
                    Tag tag = mapTag(r);
                    grouped.computeIfAbsent(id, k -> new ArrayList<>()).add(tag);
                });
        return grouped;
    }

    @Override
    public List<Tag> findTagsByWatchlistId(WatchlistId watchlistId) {
        return dsl.select(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED)
                .from(WATCHLIST_TAGS)
                .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(watchlistId.value()))
                .orderBy(TAGS.LABEL.asc())
                .fetch(JooqWatchlistTagRepository::mapTag);
    }

    @Override
    public Map<WatchlistId, List<TagLink>> findTagLinksByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = watchlistIds.stream().map(WatchlistId::value).toList();
        com.imdbselector.infrastructure.jooq.tables.Tags parentTag = TAGS.as("parent_tag");
        com.imdbselector.infrastructure.jooq.tables.Tags childTag = TAGS.as("child_tag");
        Map<WatchlistId, List<TagLink>> grouped = new LinkedHashMap<>();
        dsl.select(WATCHLIST_TAG_LINKS.WATCHLIST_ID, parentTag.SLUG, childTag.SLUG)
                .from(WATCHLIST_TAG_LINKS)
                .join(parentTag).on(parentTag.ID.eq(WATCHLIST_TAG_LINKS.PARENT_TAG_ID))
                .join(childTag).on(childTag.ID.eq(WATCHLIST_TAG_LINKS.CHILD_TAG_ID))
                .where(WATCHLIST_TAG_LINKS.WATCHLIST_ID.in(rawIds))
                .orderBy(parentTag.LABEL.asc(), childTag.LABEL.asc())
                .fetch()
                .forEach(r -> {
                    WatchlistId id = new WatchlistId(r.get(WATCHLIST_TAG_LINKS.WATCHLIST_ID));
                    TagLink link = new TagLink(
                            TagSlug.of(r.get(parentTag.SLUG)),
                            TagSlug.of(r.get(childTag.SLUG))
                    );
                    grouped.computeIfAbsent(id, k -> new ArrayList<>()).add(link);
                });
        return grouped;
    }

    @Override
    public List<TagLink> findTagLinksByWatchlistId(WatchlistId watchlistId) {
        com.imdbselector.infrastructure.jooq.tables.Tags parentTag = TAGS.as("parent_tag");
        com.imdbselector.infrastructure.jooq.tables.Tags childTag = TAGS.as("child_tag");
        return dsl.select(parentTag.SLUG, childTag.SLUG)
                .from(WATCHLIST_TAG_LINKS)
                .join(parentTag).on(parentTag.ID.eq(WATCHLIST_TAG_LINKS.PARENT_TAG_ID))
                .join(childTag).on(childTag.ID.eq(WATCHLIST_TAG_LINKS.CHILD_TAG_ID))
                .where(WATCHLIST_TAG_LINKS.WATCHLIST_ID.eq(watchlistId.value()))
                .orderBy(parentTag.LABEL.asc(), childTag.LABEL.asc())
                .fetch(r -> new TagLink(
                        TagSlug.of(r.get(parentTag.SLUG)),
                        TagSlug.of(r.get(childTag.SLUG))
                ));
    }

    @Override
    public void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs, List<TagLink> tagLinks) {
        List<String> slugStrings = tagSlugs.stream().map(TagSlug::value).toList();
        Map<String, UUID> slugToId = slugStrings.isEmpty()
                ? Map.of()
                : dsl.select(TAGS.SLUG, TAGS.ID)
                        .from(TAGS)
                        .where(TAGS.SLUG.in(slugStrings))
                        .fetchMap(TAGS.SLUG, TAGS.ID);

        for (String slug : slugStrings) {
            if (!slugToId.containsKey(slug)) {
                throw new ResourceNotFoundException("Tag not found: " + slug);
            }
        }

        dsl.deleteFrom(WATCHLIST_TAG_LINKS)
                .where(WATCHLIST_TAG_LINKS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
        dsl.deleteFrom(WATCHLIST_TAGS)
                .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();

        if (slugStrings.isEmpty()) {
            return;
        }

        List<Query> inserts = new ArrayList<>(slugStrings.size());
        for (String slug : slugStrings) {
            inserts.add(dsl.insertInto(WATCHLIST_TAGS)
                    .set(WATCHLIST_TAGS.WATCHLIST_ID, watchlistId.value())
                    .set(WATCHLIST_TAGS.TAG_ID, slugToId.get(slug))
                    .onConflictDoNothing());
        }
        dsl.batch(inserts).execute();

        if (tagLinks != null && !tagLinks.isEmpty()) {
            List<Query> linkInserts = new ArrayList<>(tagLinks.size());
            for (TagLink link : tagLinks) {
                UUID parentId = slugToId.get(link.parentSlug().value());
                UUID childId = slugToId.get(link.childSlug().value());
                if (parentId != null && childId != null) {
                    linkInserts.add(dsl.insertInto(WATCHLIST_TAG_LINKS)
                            .set(WATCHLIST_TAG_LINKS.WATCHLIST_ID, watchlistId.value())
                            .set(WATCHLIST_TAG_LINKS.PARENT_TAG_ID, parentId)
                            .set(WATCHLIST_TAG_LINKS.CHILD_TAG_ID, childId)
                            .onConflictDoNothing());
                }
            }
            if (!linkInserts.isEmpty()) {
                dsl.batch(linkInserts).execute();
            }
        }
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        dsl.deleteFrom(WATCHLIST_TAG_LINKS)
                .where(WATCHLIST_TAG_LINKS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
        dsl.deleteFrom(WATCHLIST_TAGS)
                .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }

    @Override
    public List<Tag> searchAvailableTags(String query, int limit) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return dsl.select(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED, TAGS.BLOCKED)
                    .from(TAGS)
                    .where(TAGS.CURATED.isTrue())
                    .and(TAGS.BLOCKED.isFalse())
                    .orderBy(TAGS.LABEL.asc())
                    .limit(limit)
                    .fetch(JooqWatchlistTagRepository::mapTag);
        }
        String escaped = escapeLike(normalized);
        String contains = "%" + escaped + "%";
        String prefix = escaped + "%";
        Condition matchCondition = TAGS.BLOCKED.isFalse()
                .and(DSL.lower(TAGS.LABEL).like(contains, '\\')
                        .or(DSL.lower(TAGS.SLUG).like(contains, '\\')));

        return dsl.select(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED, TAGS.BLOCKED)
                .from(TAGS)
                .where(matchCondition)
                .orderBy(
                        DSL.case_()
                                .when(DSL.lower(TAGS.LABEL).eq(normalized), 0)
                                .when(DSL.lower(TAGS.LABEL).like(prefix, '\\'), 1)
                                .otherwise(2)
                                .asc(),
                        TAGS.CURATED.desc(),
                        TAGS.LABEL.asc()
                )
                .limit(limit)
                .fetch(JooqWatchlistTagRepository::mapTag);
    }

    @Override
    public List<Tag> findCuratedTags() {
        return dsl.select(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED, TAGS.BLOCKED)
                .from(TAGS)
                .where(TAGS.CURATED.isTrue())
                .and(TAGS.BLOCKED.isFalse())
                .orderBy(TAGS.LABEL.asc())
                .fetch(JooqWatchlistTagRepository::mapTag);
    }

    @Override
    public Tag upsertTag(TagSlug slug, String label, boolean curated) {
        dsl.insertInto(TAGS)
                .set(TAGS.ID, UUID.randomUUID())
                .set(TAGS.SLUG, slug.value())
                .set(TAGS.LABEL, label)
                .set(TAGS.SOURCE, TagOrigin.SYSTEM.name())
                .set(TAGS.TMDB_KEYWORD_ID, (Long) null)
                .set(TAGS.CURATED, curated)
                .onConflict(TAGS.SLUG)
                .doUpdate()
                .set(TAGS.CURATED, curated)
                .execute();
        return findTagBySlugOrThrow(slug);
    }

    @Override
    public void ensureTagExists(TagSlug slug, String label) {
        dsl.insertInto(TAGS)
                .set(TAGS.ID, UUID.randomUUID())
                .set(TAGS.SLUG, slug.value())
                .set(TAGS.LABEL, label)
                .set(TAGS.SOURCE, TagOrigin.USER.name())
                .set(TAGS.TMDB_KEYWORD_ID, (Long) null)
                .set(TAGS.CURATED, false)
                .onConflict(TAGS.SLUG)
                .doNothing()
                .execute();
    }

    @Override
    public Tag setTagCurated(TagSlug slug, boolean curated) {
        int updated = dsl.update(TAGS)
                .set(TAGS.CURATED, curated)
                .where(TAGS.SLUG.eq(slug.value()))
                .execute();
        if (updated == 0) {
            throw new ResourceNotFoundException("Tag not found: " + slug.value());
        }
        return findTagBySlugOrThrow(slug);
    }

    private Tag findTagBySlugOrThrow(TagSlug slug) {
        Tag found = dsl.select(TAGS.ID, TAGS.SLUG, TAGS.LABEL, TAGS.SOURCE, TAGS.TMDB_KEYWORD_ID, TAGS.CURATED, TAGS.BLOCKED)
                .from(TAGS)
                .where(TAGS.SLUG.eq(slug.value()))
                .fetchOne(JooqWatchlistTagRepository::mapTag);
        if (found == null) {
            throw new ResourceNotFoundException("Tag not found: " + slug.value());
        }
        return found;
    }

    static Tag mapTag(Record r) {
        Boolean curated = r.get(TAGS.CURATED);
        Boolean blocked = r.field(TAGS.BLOCKED) == null ? Boolean.FALSE : r.get(TAGS.BLOCKED);
        return new Tag(
                new TagId(r.get(TAGS.ID)),
                TagSlug.of(r.get(TAGS.SLUG)),
                r.get(TAGS.LABEL),
                TagOrigin.valueOf(r.get(TAGS.SOURCE)),
                r.get(TAGS.TMDB_KEYWORD_ID),
                Boolean.TRUE.equals(curated),
                Boolean.TRUE.equals(blocked)
        );
    }

    static String escapeLike(String raw) {
        return raw
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
