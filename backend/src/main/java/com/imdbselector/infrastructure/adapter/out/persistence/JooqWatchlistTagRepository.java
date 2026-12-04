package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Query;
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

public final class JooqWatchlistTagRepository implements WatchlistTagRepository {
    private final DSLContext dsl;

    public JooqWatchlistTagRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl);
    }

    @Override
    public Map<WatchlistId, List<WatchlistTag>> findTagsByWatchlistIds(Collection<WatchlistId> watchlistIds) {
        if (watchlistIds == null || watchlistIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> rawIds = watchlistIds.stream().map(WatchlistId::value).toList();
        Map<WatchlistId, List<WatchlistTag>> grouped = new LinkedHashMap<>();
        dsl.select(WATCHLIST_TAGS.WATCHLIST_ID, TAGS.SLUG, TAGS.LABEL)
                .from(WATCHLIST_TAGS)
                .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                .where(WATCHLIST_TAGS.WATCHLIST_ID.in(rawIds))
                .orderBy(TAGS.LABEL.asc())
                .fetch()
                .forEach(r -> {
                    WatchlistId id = new WatchlistId(r.get(WATCHLIST_TAGS.WATCHLIST_ID));
                    WatchlistTag tag = new WatchlistTag(TagSlug.of(r.get(TAGS.SLUG)), r.get(TAGS.LABEL));
                    grouped.computeIfAbsent(id, k -> new ArrayList<>()).add(tag);
                });
        return grouped;
    }

    @Override
    public List<WatchlistTag> findTagsByWatchlistId(WatchlistId watchlistId) {
        return dsl.select(TAGS.SLUG, TAGS.LABEL)
                .from(WATCHLIST_TAGS)
                .join(TAGS).on(TAGS.ID.eq(WATCHLIST_TAGS.TAG_ID))
                .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(watchlistId.value()))
                .orderBy(TAGS.LABEL.asc())
                .fetch(r -> new WatchlistTag(TagSlug.of(r.get(TAGS.SLUG)), r.get(TAGS.LABEL)));
    }

    @Override
    public void replaceTags(WatchlistId watchlistId, List<TagSlug> tagSlugs) {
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
    }

    @Override
    public void deleteByWatchlistId(WatchlistId watchlistId) {
        dsl.deleteFrom(WATCHLIST_TAGS)
                .where(WATCHLIST_TAGS.WATCHLIST_ID.eq(watchlistId.value()))
                .execute();
    }

    @Override
    public List<WatchlistTag> searchAvailableTags(String query, int limit) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return dsl.select(TAGS.SLUG, TAGS.LABEL)
                    .from(TAGS)
                    .orderBy(TAGS.LABEL.asc())
                    .limit(limit)
                    .fetch(r -> new WatchlistTag(TagSlug.of(r.get(TAGS.SLUG)), r.get(TAGS.LABEL)));
        }
        String escaped = escapeLike(normalized);
        String contains = "%" + escaped + "%";
        String prefix = escaped + "%";
        Condition matchCondition = DSL.lower(TAGS.LABEL).like(contains, '\\')
                .or(DSL.lower(TAGS.SLUG).like(contains, '\\'));

        return dsl.select(TAGS.SLUG, TAGS.LABEL)
                .from(TAGS)
                .where(matchCondition)
                .orderBy(
                        DSL.case_()
                                .when(DSL.lower(TAGS.LABEL).eq(normalized), 0)
                                .when(DSL.lower(TAGS.LABEL).like(prefix, '\\'), 1)
                                .otherwise(2)
                                .asc(),
                        TAGS.LABEL.asc()
                )
                .limit(limit)
                .fetch(r -> new WatchlistTag(TagSlug.of(r.get(TAGS.SLUG)), r.get(TAGS.LABEL)));
    }

    static String escapeLike(String raw) {
        return raw
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
