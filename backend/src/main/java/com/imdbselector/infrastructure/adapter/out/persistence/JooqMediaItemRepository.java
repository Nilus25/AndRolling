package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import org.jooq.DSLContext;
import org.jooq.Query;
import org.jooq.Record;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;

public final class JooqMediaItemRepository implements MediaItemRepository {
    private static final int ITEM_BATCH_SIZE = 500;
    private static final int GENRE_BATCH_SIZE = 1000;

    private final DSLContext dsl;
    private final Clock clock;

    public JooqMediaItemRepository(DSLContext dsl) {
        this(dsl, Clock.systemUTC());
    }

    public JooqMediaItemRepository(DSLContext dsl, Clock clock) {
        this.dsl = Objects.requireNonNull(dsl);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public void upsertAll(List<MediaItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

            for (int start = 0; start < items.size(); start += ITEM_BATCH_SIZE) {
                int end = Math.min(start + ITEM_BATCH_SIZE, items.size());
                List<MediaItem> chunk = items.subList(start, end);
                upsertChunk(tx, chunk, now);
            }
        });
    }

    private static void upsertChunk(DSLContext tx, List<MediaItem> chunk, OffsetDateTime now) {
        List<Query> upsertQueries = new ArrayList<>(chunk.size());
        List<String> chunkIds = new ArrayList<>(chunk.size());
        List<Query> genreInsertQueries = new ArrayList<>();

        for (MediaItem item : chunk) {
            String rawId = item.imdbId().value();
            chunkIds.add(rawId);
            upsertQueries.add(buildUpsertQuery(tx, item, now));
            for (Genre genre : item.genres()) {
                genreInsertQueries.add(
                        tx.insertInto(MEDIA_ITEM_GENRES)
                                .set(MEDIA_ITEM_GENRES.IMDB_ID, rawId)
                                .set(MEDIA_ITEM_GENRES.GENRE, genre.label())
                                .onConflictDoNothing()
                );
            }
        }

        tx.batch(upsertQueries).execute();
        tx.deleteFrom(MEDIA_ITEM_GENRES)
                .where(MEDIA_ITEM_GENRES.IMDB_ID.in(chunkIds))
                .execute();

        for (int start = 0; start < genreInsertQueries.size(); start += GENRE_BATCH_SIZE) {
            int end = Math.min(start + GENRE_BATCH_SIZE, genreInsertQueries.size());
            tx.batch(genreInsertQueries.subList(start, end)).execute();
        }
    }

    private static Query buildUpsertQuery(DSLContext tx, MediaItem item, OffsetDateTime now) {
        return tx.insertInto(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.IMDB_ID, item.imdbId().value())
                .set(MEDIA_ITEMS.TITLE, item.title())
                .set(MEDIA_ITEMS.ORIGINAL_TITLE, item.originalTitle())
                .set(MEDIA_ITEMS.DIRECTOR, item.director())
                .set(MEDIA_ITEMS.RELEASE_YEAR, item.releaseYear() == null ? null : item.releaseYear().value())
                .set(MEDIA_ITEMS.RATING, item.rating() == null ? null : item.rating().value())
                .set(MEDIA_ITEMS.RUNTIME_MINS, item.runtimeMinutes())
                .set(MEDIA_ITEMS.NUM_VOTES, item.numVotes())
                .set(MEDIA_ITEMS.MEDIA_TYPE, item.mediaType().label())
                .set(MEDIA_ITEMS.IMDB_URL, item.imdbUrl())
                .set(MEDIA_ITEMS.SOURCE, item.source().name())
                .set(MEDIA_ITEMS.UPDATED_AT, now)
                .onConflict(MEDIA_ITEMS.IMDB_ID)
                .doUpdate()
                .set(MEDIA_ITEMS.TITLE, item.title())
                .set(MEDIA_ITEMS.ORIGINAL_TITLE, DSL.coalesce(DSL.val(item.originalTitle()), MEDIA_ITEMS.ORIGINAL_TITLE))
                .set(MEDIA_ITEMS.DIRECTOR, item.director())
                .set(MEDIA_ITEMS.RELEASE_YEAR, item.releaseYear() == null ? null : item.releaseYear().value())
                .set(MEDIA_ITEMS.RATING, item.rating() == null ? null : item.rating().value())
                .set(MEDIA_ITEMS.RUNTIME_MINS, DSL.coalesce(DSL.val(item.runtimeMinutes()), MEDIA_ITEMS.RUNTIME_MINS))
                .set(MEDIA_ITEMS.NUM_VOTES, DSL.coalesce(DSL.val(item.numVotes()), MEDIA_ITEMS.NUM_VOTES))
                .set(MEDIA_ITEMS.MEDIA_TYPE, item.mediaType().label())
                .set(MEDIA_ITEMS.IMDB_URL, item.imdbUrl())
                .set(MEDIA_ITEMS.SOURCE, item.source().name())
                .set(MEDIA_ITEMS.UPDATED_AT, now);
    }

    @Override
    public Optional<MediaItem> findById(ImdbId imdbId) {
        return findByIds(List.of(imdbId)).stream().findFirst();
    }

    @Override
    public List<MediaItem> findByIds(Collection<ImdbId> imdbIds) {
        if (imdbIds == null || imdbIds.isEmpty()) {
            return List.of();
        }
        List<String> rawIds = imdbIds.stream().map(ImdbId::value).toList();

        Map<String, Set<Genre>> genresByImdbId = dsl.selectFrom(MEDIA_ITEM_GENRES)
                .where(MEDIA_ITEM_GENRES.IMDB_ID.in(rawIds))
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(
                        r -> r.get(MEDIA_ITEM_GENRES.IMDB_ID),
                        Collectors.mapping(r -> Genre.fromLabel(r.get(MEDIA_ITEM_GENRES.GENRE)), Collectors.toSet())
                ));

        return dsl.selectFrom(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.IMDB_ID.in(rawIds))
                .fetch()
                .map(r -> mapRecord(r, genresByImdbId.getOrDefault(r.get(MEDIA_ITEMS.IMDB_ID), Set.of())));
    }

    private MediaItem mapRecord(Record r, Set<Genre> genres) {
        Integer year = r.get(MEDIA_ITEMS.RELEASE_YEAR);
        BigDecimal rating = r.get(MEDIA_ITEMS.RATING);
        return new MediaItem(
                new ImdbId(r.get(MEDIA_ITEMS.IMDB_ID)),
                r.get(MEDIA_ITEMS.TITLE),
                r.get(MEDIA_ITEMS.ORIGINAL_TITLE),
                r.get(MEDIA_ITEMS.DIRECTOR),
                year == null ? null : new ReleaseYear(year),
                rating == null ? null : new Rating(rating),
                r.get(MEDIA_ITEMS.RUNTIME_MINS),
                r.get(MEDIA_ITEMS.NUM_VOTES),
                MediaType.fromLabel(r.get(MEDIA_ITEMS.MEDIA_TYPE)),
                r.get(MEDIA_ITEMS.IMDB_URL),
                genres,
                MetadataSource.valueOf(r.get(MEDIA_ITEMS.SOURCE))
        );
    }

    @Override
    public long countAll() {
        Integer count = dsl.selectCount().from(MEDIA_ITEMS).fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }
}
