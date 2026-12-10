package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Query;
import org.jooq.Record;
import org.jooq.Record3;
import org.jooq.SelectFieldOrAsterisk;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.imdbselector.infrastructure.jooq.Tables.GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEM_GENRES;
import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_TYPES;
import static com.imdbselector.infrastructure.jooq.Tables.WATCHLIST_ITEMS;

public final class JooqMediaItemRepository implements MediaItemRepository {
    private static final int ITEM_BATCH_SIZE = 500;

    static final SelectFieldOrAsterisk[] MEDIA_ITEM_SELECT_FIELDS = new SelectFieldOrAsterisk[] {
            MEDIA_ITEMS.ID,
            MEDIA_ITEMS.IMDB_ID,
            MEDIA_ITEMS.TMDB_ID,
            MEDIA_ITEMS.TITLE,
            MEDIA_ITEMS.ORIGINAL_TITLE,
            MEDIA_ITEMS.DIRECTOR,
            MEDIA_ITEMS.RELEASE_YEAR,
            MEDIA_ITEMS.IMDB_RATING,
            MEDIA_ITEMS.IMDB_VOTES,
            MEDIA_ITEMS.TMDB_RATING,
            MEDIA_ITEMS.TMDB_VOTES,
            MEDIA_ITEMS.RT_CRITIC_SCORE,
            MEDIA_ITEMS.METACRITIC_SCORE,
            MEDIA_ITEMS.RUNTIME_MINS,
            MEDIA_TYPES.CODE,
            MEDIA_ITEMS.POSTER_PATH,
            MEDIA_ITEMS.ORIGINAL_LANGUAGE,
            MEDIA_ITEMS.ORIGIN_COUNTRY,
            MEDIA_ITEMS.RATED,
            MEDIA_ITEMS.OVERVIEW,
            MEDIA_ITEMS.IMDB_URL,
            MEDIA_ITEMS.SOURCE,
            MEDIA_ITEMS.OMDB_ENRICHED_AT,
            MEDIA_ITEMS.APP_RATING_SUM,
            MEDIA_ITEMS.APP_RATING_COUNT,
            MEDIA_ITEMS.BACKDROP_PATH,
            MEDIA_ITEMS.TAGLINE,
            MEDIA_ITEMS.TRAILER_YOUTUBE_KEY,
            MEDIA_ITEMS.TMDB_POPULARITY,
            MEDIA_ITEMS.NUMBER_OF_SEASONS,
            MEDIA_ITEMS.NUMBER_OF_EPISODES,
            MEDIA_ITEMS.SERIES_STATUS,
            MEDIA_ITEMS.AWARDS_TEXT,
            MEDIA_ITEMS.TMDB_COLLECTION_ID,
            MEDIA_ITEMS.COLLECTION_POSITION,
            MEDIA_ITEMS.TMDB_ENRICHED_AT,
            MEDIA_ITEMS.TMDB_EXPIRES_AT
    };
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
    public Optional<MediaItem> findById(MediaId id) {
        if (id == null) {
            return Optional.empty();
        }
        return findByIds(List.of(id)).stream().findFirst();
    }

    @Override
    public List<MediaItem> findByIds(Collection<MediaId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<UUID> rawIds = ids.stream().map(MediaId::value).toList();
        return fetchWhere(MEDIA_ITEMS.ID.in(rawIds));
    }

    @Override
    public Optional<MediaItem> findByImdbId(ImdbId imdbId) {
        if (imdbId == null) {
            return Optional.empty();
        }
        return findByImdbIds(List.of(imdbId)).stream().findFirst();
    }

    @Override
    public List<MediaItem> findByImdbIds(Collection<ImdbId> imdbIds) {
        if (imdbIds == null || imdbIds.isEmpty()) {
            return List.of();
        }
        List<String> rawIds = imdbIds.stream().map(ImdbId::value).toList();
        return fetchWhere(MEDIA_ITEMS.IMDB_ID.in(rawIds));
    }

    @Override
    public Optional<MediaItem> findByTmdbId(long tmdbId) {
        return findByTmdbIds(List.of(tmdbId)).stream().findFirst();
    }

    @Override
    public Optional<MediaItem> findByTmdbId(long tmdbId, MediaType mediaType) {
        if (mediaType == null) {
            return findByTmdbId(tmdbId);
        }
        return fetchWhere(MEDIA_ITEMS.TMDB_ID.eq(tmdbId).and(MEDIA_TYPES.CODE.eq(mediaType.name())))
                .stream()
                .findFirst();
    }

    @Override
    public List<MediaItem> findByTmdbIds(Collection<Long> tmdbIds) {
        if (tmdbIds == null || tmdbIds.isEmpty()) {
            return List.of();
        }
        return fetchWhere(MEDIA_ITEMS.TMDB_ID.in(tmdbIds));
    }

    @Override
    public List<MediaItem> findByLowerTitles(Collection<String> lowerTitles) {
        if (lowerTitles == null || lowerTitles.isEmpty()) {
            return List.of();
        }
        List<String> distinctNormalized = lowerTitles.stream()
                .filter(Objects::nonNull)
                .map(value -> value.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        if (distinctNormalized.isEmpty()) {
            return List.of();
        }
        Map<MediaId, MediaItem> deduplicated = new LinkedHashMap<>();
        for (int start = 0; start < distinctNormalized.size(); start += ITEM_BATCH_SIZE) {
            int end = Math.min(start + ITEM_BATCH_SIZE, distinctNormalized.size());
            List<String> chunk = distinctNormalized.subList(start, end);
            Condition condition = DSL.lower(MEDIA_ITEMS.TITLE).in(chunk)
                    .or(DSL.lower(MEDIA_ITEMS.ORIGINAL_TITLE).in(chunk));
            for (MediaItem item : fetchWhere(condition)) {
                deduplicated.putIfAbsent(item.id(), item);
            }
        }
        return List.copyOf(deduplicated.values());
    }

    @Override
    public void insertMissing(List<MediaItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
            Map<String, UUID> mediaTypeIds = loadMediaTypeIds(tx);
            Map<String, UUID> genreIds = loadGenreIds(tx);

            for (int start = 0; start < items.size(); start += ITEM_BATCH_SIZE) {
                int end = Math.min(start + ITEM_BATCH_SIZE, items.size());
                insertMissingChunk(tx, items.subList(start, end), mediaTypeIds, genreIds, now);
            }
        });
    }

    @Override
    public void upsertAuthoritative(List<MediaItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        dsl.transaction(cfg -> {
            DSLContext tx = cfg.dsl();
            OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
            Map<String, UUID> mediaTypeIds = loadMediaTypeIds(tx);
            Map<String, UUID> genreIds = loadGenreIds(tx);

            for (int start = 0; start < items.size(); start += ITEM_BATCH_SIZE) {
                int end = Math.min(start + ITEM_BATCH_SIZE, items.size());
                upsertChunk(tx, items.subList(start, end), mediaTypeIds, genreIds, now);
            }
        });
    }

    @Override
    public List<Genre> findDistinctGenres() {
        return dsl.selectDistinct(GENRES.CODE, GENRES.LABEL)
                .from(GENRES)
                .innerJoin(MEDIA_ITEM_GENRES).on(MEDIA_ITEM_GENRES.GENRE_ID.eq(GENRES.ID))
                .orderBy(GENRES.LABEL.asc())
                .fetch(r -> Genre.valueOf(r.get(GENRES.CODE)));
    }

    @Override
    public List<MediaType> findDistinctMediaTypes() {
        return dsl.selectDistinct(MEDIA_TYPES.CODE, MEDIA_TYPES.LABEL)
                .from(MEDIA_TYPES)
                .innerJoin(MEDIA_ITEMS).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .orderBy(MEDIA_TYPES.LABEL.asc())
                .fetch(r -> MediaType.valueOf(r.get(MEDIA_TYPES.CODE)));
    }

    @Override
    public Optional<Integer> findMinReleaseYear() {
        Integer minYear = dsl.select(DSL.min(MEDIA_ITEMS.RELEASE_YEAR))
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.RELEASE_YEAR.isNotNull())
                .fetchOne(0, Integer.class);
        return Optional.ofNullable(minYear);
    }

    @Override
    public List<MediaItem> findItemsNeedingTmdbBackfill(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return fetchWhereLimited(
                MEDIA_ITEMS.TMDB_ID.isNull()
                        .and(MEDIA_ITEMS.IMDB_ID.isNotNull())
                        .and(MEDIA_ITEMS.SOURCE.in(MetadataSource.CSV.name(), MetadataSource.OMDB.name())),
                limit
        );
    }

    @Override
    public List<MediaItem> findItemsNeedingTmdbEnrichment(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        Condition needsBackfill = MEDIA_ITEMS.TMDB_ID.isNull()
                .and(MEDIA_ITEMS.IMDB_ID.isNotNull())
                .and(MEDIA_ITEMS.TMDB_ENRICHED_AT.isNull());
        Condition needsV12Enrichment = MEDIA_ITEMS.TMDB_ID.isNotNull()
                .and(MEDIA_ITEMS.TMDB_ENRICHED_AT.isNull());
        Condition unenrichedCondition = needsBackfill.or(needsV12Enrichment);
        Condition inAnyWatchlist = DSL.exists(
                DSL.selectOne()
                        .from(WATCHLIST_ITEMS)
                        .where(WATCHLIST_ITEMS.MEDIA_ID.eq(MEDIA_ITEMS.ID))
        );

        List<MediaItem> result = new ArrayList<>(fetchWhereLimited(unenrichedCondition.and(inAnyWatchlist), limit));
        if (result.size() < limit) {
            int remaining = limit - result.size();
            result.addAll(fetchWhereLimited(unenrichedCondition.and(DSL.not(inAnyWatchlist)), remaining));
        }
        if (result.size() < limit) {
            int remaining = limit - result.size();
            Condition expired = MEDIA_ITEMS.TMDB_ID.isNotNull()
                    .and(MEDIA_ITEMS.TMDB_EXPIRES_AT.isNotNull())
                    .and(MEDIA_ITEMS.TMDB_EXPIRES_AT.lt(now));
            result.addAll(fetchWhereLimited(expired, remaining));
        }
        return List.copyOf(result);
    }

    @Override
    public List<MediaItem> findItemsNeedingOmdbEnrichment(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return fetchWhereLimited(
                MEDIA_ITEMS.OMDB_ENRICHED_AT.isNull().and(MEDIA_ITEMS.IMDB_ID.isNotNull()),
                limit
        );
    }

    @Override
    public long countAll() {
        Integer count = dsl.selectCount().from(MEDIA_ITEMS).fetchOne(0, Integer.class);
        return count == null ? 0L : count.longValue();
    }

    private List<MediaItem> fetchWhere(Condition condition) {
        List<Record> rows = dsl.select(MEDIA_ITEM_SELECT_FIELDS)
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(condition)
                .fetch()
                .map(r -> (Record) r);
        return mapRowsWithGenres(dsl, rows);
    }

    private List<MediaItem> fetchWhereLimited(Condition condition, int limit) {
        List<Record> rows = dsl.select(
                        MEDIA_ITEMS.ID,
                        MEDIA_ITEMS.IMDB_ID,
                        MEDIA_ITEMS.TMDB_ID,
                        MEDIA_ITEMS.TITLE,
                        MEDIA_ITEMS.ORIGINAL_TITLE,
                        MEDIA_ITEMS.DIRECTOR,
                        MEDIA_ITEMS.RELEASE_YEAR,
                        MEDIA_ITEMS.IMDB_RATING,
                        MEDIA_ITEMS.IMDB_VOTES,
                        MEDIA_ITEMS.TMDB_RATING,
                        MEDIA_ITEMS.TMDB_VOTES,
                        MEDIA_ITEMS.RT_CRITIC_SCORE,
                        MEDIA_ITEMS.METACRITIC_SCORE,
                        MEDIA_ITEMS.RUNTIME_MINS,
                        MEDIA_TYPES.CODE,
                        MEDIA_ITEMS.POSTER_PATH,
                        MEDIA_ITEMS.ORIGINAL_LANGUAGE,
                        MEDIA_ITEMS.ORIGIN_COUNTRY,
                        MEDIA_ITEMS.RATED,
                        MEDIA_ITEMS.OVERVIEW,
                        MEDIA_ITEMS.IMDB_URL,
                        MEDIA_ITEMS.SOURCE,
                        MEDIA_ITEMS.OMDB_ENRICHED_AT,
                        MEDIA_ITEMS.APP_RATING_SUM,
                        MEDIA_ITEMS.APP_RATING_COUNT,
                        MEDIA_ITEMS.BACKDROP_PATH,
                        MEDIA_ITEMS.TAGLINE,
                        MEDIA_ITEMS.TRAILER_YOUTUBE_KEY,
                        MEDIA_ITEMS.TMDB_POPULARITY,
                        MEDIA_ITEMS.NUMBER_OF_SEASONS,
                        MEDIA_ITEMS.NUMBER_OF_EPISODES,
                        MEDIA_ITEMS.SERIES_STATUS,
                        MEDIA_ITEMS.AWARDS_TEXT,
                        MEDIA_ITEMS.TMDB_COLLECTION_ID,
                        MEDIA_ITEMS.COLLECTION_POSITION,
                        MEDIA_ITEMS.TMDB_ENRICHED_AT,
                        MEDIA_ITEMS.TMDB_EXPIRES_AT
                )
                .from(MEDIA_ITEMS)
                .innerJoin(MEDIA_TYPES).on(MEDIA_ITEMS.MEDIA_TYPE_ID.eq(MEDIA_TYPES.ID))
                .where(condition)
                .orderBy(MEDIA_ITEMS.CREATED_AT.asc(), MEDIA_ITEMS.ID.asc())
                .limit(limit)
                .fetch()
                .map(r -> (Record) r);
        return mapRowsWithGenres(dsl, rows);
    }

    static List<MediaItem> mapRowsWithGenres(DSLContext dsl, List<Record> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<UUID> mediaIds = rows.stream().map(r -> r.get(MEDIA_ITEMS.ID)).toList();
        Map<UUID, Set<Genre>> genresByMediaId = dsl.select(MEDIA_ITEM_GENRES.MEDIA_ID, GENRES.CODE)
                .from(MEDIA_ITEM_GENRES)
                .innerJoin(GENRES).on(MEDIA_ITEM_GENRES.GENRE_ID.eq(GENRES.ID))
                .where(MEDIA_ITEM_GENRES.MEDIA_ID.in(mediaIds))
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(
                        r -> r.get(MEDIA_ITEM_GENRES.MEDIA_ID),
                        Collectors.mapping(r -> Genre.valueOf(r.get(GENRES.CODE)), Collectors.toSet())
                ));

        return rows.stream()
                .map(r -> mapRecord(r, genresByMediaId.getOrDefault(r.get(MEDIA_ITEMS.ID), Set.of())))
                .toList();
    }

    static MediaItem mapRecord(Record r, Set<Genre> genres) {
        String rawImdbId = r.get(MEDIA_ITEMS.IMDB_ID);
        Integer year = r.get(MEDIA_ITEMS.RELEASE_YEAR);
        BigDecimal imdbRating = r.get(MEDIA_ITEMS.IMDB_RATING);
        BigDecimal tmdbRating = r.get(MEDIA_ITEMS.TMDB_RATING);
        Short rtScore = r.get(MEDIA_ITEMS.RT_CRITIC_SCORE);
        Short metacriticScore = r.get(MEDIA_ITEMS.METACRITIC_SCORE);
        OffsetDateTime omdbEnrichedAt = r.get(MEDIA_ITEMS.OMDB_ENRICHED_AT);
        BigDecimal appRatingSum = r.get(MEDIA_ITEMS.APP_RATING_SUM);
        Integer rawAppRatingCount = r.get(MEDIA_ITEMS.APP_RATING_COUNT);
        int appRatingCount = rawAppRatingCount == null ? 0 : rawAppRatingCount;
        BigDecimal appRating = (appRatingCount > 0 && appRatingSum != null)
                ? appRatingSum.divide(BigDecimal.valueOf(appRatingCount), 2, RoundingMode.HALF_UP)
                : null;

        OffsetDateTime tmdbEnrichedAt = r.get(MEDIA_ITEMS.TMDB_ENRICHED_AT);
        OffsetDateTime tmdbExpiresAt = r.get(MEDIA_ITEMS.TMDB_EXPIRES_AT);
        SeriesRun seriesRun = SeriesRun.ofNullable(
                r.get(MEDIA_ITEMS.NUMBER_OF_SEASONS),
                r.get(MEDIA_ITEMS.NUMBER_OF_EPISODES),
                r.get(MEDIA_ITEMS.SERIES_STATUS)
        );
        FranchisePlacement franchise = FranchisePlacement.ofNullable(
                r.get(MEDIA_ITEMS.TMDB_COLLECTION_ID),
                r.get(MEDIA_ITEMS.COLLECTION_POSITION)
        );

        return new MediaItem(
                new MediaId(r.get(MEDIA_ITEMS.ID)),
                rawImdbId == null ? null : new ImdbId(rawImdbId),
                r.get(MEDIA_ITEMS.TMDB_ID),
                r.get(MEDIA_ITEMS.TITLE),
                r.get(MEDIA_ITEMS.ORIGINAL_TITLE),
                r.get(MEDIA_ITEMS.DIRECTOR),
                year == null ? null : new ReleaseYear(year),
                imdbRating == null ? null : new Rating(imdbRating),
                r.get(MEDIA_ITEMS.IMDB_VOTES),
                tmdbRating == null ? null : new Rating(tmdbRating),
                r.get(MEDIA_ITEMS.TMDB_VOTES),
                rtScore == null ? null : rtScore.intValue(),
                metacriticScore == null ? null : metacriticScore.intValue(),
                r.get(MEDIA_ITEMS.RUNTIME_MINS),
                MediaType.valueOf(r.get(MEDIA_TYPES.CODE)),
                r.get(MEDIA_ITEMS.POSTER_PATH),
                r.get(MEDIA_ITEMS.ORIGINAL_LANGUAGE),
                r.get(MEDIA_ITEMS.ORIGIN_COUNTRY),
                r.get(MEDIA_ITEMS.RATED),
                r.get(MEDIA_ITEMS.OVERVIEW),
                r.get(MEDIA_ITEMS.IMDB_URL),
                genres,
                MetadataSource.valueOf(r.get(MEDIA_ITEMS.SOURCE)),
                omdbEnrichedAt == null ? null : omdbEnrichedAt.toInstant(),
                appRating,
                appRatingCount,
                r.get(MEDIA_ITEMS.BACKDROP_PATH),
                r.get(MEDIA_ITEMS.TAGLINE),
                YoutubeTrailerKey.ofNullable(r.get(MEDIA_ITEMS.TRAILER_YOUTUBE_KEY)),
                r.get(MEDIA_ITEMS.TMDB_POPULARITY),
                seriesRun,
                r.get(MEDIA_ITEMS.AWARDS_TEXT),
                franchise,
                tmdbEnrichedAt == null ? null : tmdbEnrichedAt.toInstant(),
                tmdbExpiresAt == null ? null : tmdbExpiresAt.toInstant()
        );
    }

    private static Map<String, UUID> loadMediaTypeIds(DSLContext tx) {
        return tx.select(MEDIA_TYPES.CODE, MEDIA_TYPES.ID)
                .from(MEDIA_TYPES)
                .fetchMap(MEDIA_TYPES.CODE, MEDIA_TYPES.ID);
    }

    private static Map<String, UUID> loadGenreIds(DSLContext tx) {
        return tx.select(GENRES.CODE, GENRES.ID)
                .from(GENRES)
                .fetchMap(GENRES.CODE, GENRES.ID);
    }

    private static void insertMissingChunk(
            DSLContext tx,
            List<MediaItem> chunk,
            Map<String, UUID> mediaTypeIds,
            Map<String, UUID> genreIds,
            OffsetDateTime now
    ) {
        Set<UUID> existingIds = loadExistingIds(tx, chunk);
        Map<String, UUID> idByImdb = loadIdsByImdb(tx, chunk);
        Map<TmdbTypeKey, UUID> idByTmdb = loadIdsByTmdb(tx, chunk);

        Set<UUID> seenIds = new HashSet<>(existingIds);
        Set<String> seenImdb = new HashSet<>(idByImdb.keySet());
        Set<TmdbTypeKey> seenTmdb = new HashSet<>(idByTmdb.keySet());

        List<MediaItem> toInsert = new ArrayList<>();
        for (MediaItem item : chunk) {
            UUID rawId = item.id().value();
            String rawImdb = item.imdbId() == null ? null : item.imdbId().value();
            UUID mediaTypeId = requireMediaTypeId(mediaTypeIds, item.mediaType());
            TmdbTypeKey tmdbKey = item.tmdbId() == null ? null : new TmdbTypeKey(item.tmdbId(), mediaTypeId);
            if (seenIds.contains(rawId)
                    || (rawImdb != null && seenImdb.contains(rawImdb))
                    || (tmdbKey != null && seenTmdb.contains(tmdbKey))) {
                continue;
            }
            seenIds.add(rawId);
            if (rawImdb != null) {
                seenImdb.add(rawImdb);
            }
            if (tmdbKey != null) {
                seenTmdb.add(tmdbKey);
            }
            toInsert.add(item);
        }

        if (toInsert.isEmpty()) {
            return;
        }

        List<Query> insertQueries = new ArrayList<>(toInsert.size());
        List<UUID> candidateIds = new ArrayList<>(toInsert.size());
        for (MediaItem item : toInsert) {
            UUID mediaTypeId = requireMediaTypeId(mediaTypeIds, item.mediaType());
            candidateIds.add(item.id().value());
            insertQueries.add(buildInsertMissingQuery(tx, item, mediaTypeId, now));
        }

        tx.batch(insertQueries).execute();

        Set<UUID> insertedIds = tx.select(MEDIA_ITEMS.ID)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.ID.in(candidateIds))
                .fetchSet(MEDIA_ITEMS.ID);

        List<Query> genreQueries = new ArrayList<>();
        for (MediaItem item : toInsert) {
            if (!insertedIds.contains(item.id().value())) {
                continue;
            }
            for (Genre genre : item.genres()) {
                UUID genreId = requireGenreId(genreIds, genre);
                genreQueries.add(
                        tx.insertInto(MEDIA_ITEM_GENRES)
                                .set(MEDIA_ITEM_GENRES.MEDIA_ID, item.id().value())
                                .set(MEDIA_ITEM_GENRES.GENRE_ID, genreId)
                                .onConflictDoNothing()
                );
            }
        }
        executeBatched(tx, genreQueries, GENRE_BATCH_SIZE);
    }

    private static void upsertChunk(
            DSLContext tx,
            List<MediaItem> chunk,
            Map<String, UUID> mediaTypeIds,
            Map<String, UUID> genreIds,
            OffsetDateTime now
    ) {
        Set<UUID> existingIds = loadExistingIds(tx, chunk);
        Map<String, UUID> idByImdb = new HashMap<>(loadIdsByImdb(tx, chunk));
        Map<TmdbTypeKey, UUID> idByTmdb = new HashMap<>(loadIdsByTmdb(tx, chunk));

        Map<UUID, MediaItem> resolvedByTargetId = new LinkedHashMap<>();
        for (MediaItem item : chunk) {
            UUID mediaTypeId = requireMediaTypeId(mediaTypeIds, item.mediaType());
            UUID targetId = resolveCanonicalId(item, mediaTypeId, existingIds, idByImdb, idByTmdb);
            existingIds.add(targetId);
            if (item.imdbId() != null) {
                idByImdb.putIfAbsent(item.imdbId().value(), targetId);
            }
            if (item.tmdbId() != null) {
                idByTmdb.putIfAbsent(new TmdbTypeKey(item.tmdbId(), mediaTypeId), targetId);
            }
            resolvedByTargetId.put(targetId, item);
        }

        List<Query> upsertQueries = new ArrayList<>(resolvedByTargetId.size());
        List<UUID> targetIds = new ArrayList<>(resolvedByTargetId.size());
        List<Query> genreInsertQueries = new ArrayList<>();

        for (Map.Entry<UUID, MediaItem> entry : resolvedByTargetId.entrySet()) {
            UUID targetId = entry.getKey();
            MediaItem item = entry.getValue();
            UUID mediaTypeId = requireMediaTypeId(mediaTypeIds, item.mediaType());
            targetIds.add(targetId);
            upsertQueries.add(buildUpsertQuery(tx, targetId, item, mediaTypeId, now));
            for (Genre genre : item.genres()) {
                UUID genreId = requireGenreId(genreIds, genre);
                genreInsertQueries.add(
                        tx.insertInto(MEDIA_ITEM_GENRES)
                                .set(MEDIA_ITEM_GENRES.MEDIA_ID, targetId)
                                .set(MEDIA_ITEM_GENRES.GENRE_ID, genreId)
                                .onConflictDoNothing()
                );
            }
        }

        tx.batch(upsertQueries).execute();
        tx.deleteFrom(MEDIA_ITEM_GENRES)
                .where(MEDIA_ITEM_GENRES.MEDIA_ID.in(targetIds))
                .execute();
        executeBatched(tx, genreInsertQueries, GENRE_BATCH_SIZE);
    }

    private static UUID resolveCanonicalId(
            MediaItem item,
            UUID mediaTypeId,
            Set<UUID> existingIds,
            Map<String, UUID> idByImdb,
            Map<TmdbTypeKey, UUID> idByTmdb
    ) {
        UUID rawId = item.id().value();
        if (existingIds.contains(rawId)) {
            return rawId;
        }
        if (item.imdbId() != null) {
            UUID byImdb = idByImdb.get(item.imdbId().value());
            if (byImdb != null) {
                return byImdb;
            }
        }
        if (item.tmdbId() != null) {
            UUID byTmdb = idByTmdb.get(new TmdbTypeKey(item.tmdbId(), mediaTypeId));
            if (byTmdb != null) {
                return byTmdb;
            }
        }
        return rawId;
    }

    private static Set<UUID> loadExistingIds(DSLContext tx, List<MediaItem> chunk) {
        List<UUID> ids = chunk.stream().map(item -> item.id().value()).toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(tx.select(MEDIA_ITEMS.ID)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.ID.in(ids))
                .fetchSet(MEDIA_ITEMS.ID));
    }

    private static Map<String, UUID> loadIdsByImdb(DSLContext tx, List<MediaItem> chunk) {
        List<String> imdbIds = chunk.stream()
                .map(MediaItem::imdbId)
                .filter(Objects::nonNull)
                .map(ImdbId::value)
                .distinct()
                .toList();
        if (imdbIds.isEmpty()) {
            return Map.of();
        }
        return tx.select(MEDIA_ITEMS.IMDB_ID, MEDIA_ITEMS.ID)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.IMDB_ID.in(imdbIds))
                .fetchMap(MEDIA_ITEMS.IMDB_ID, MEDIA_ITEMS.ID);
    }

    private static Map<TmdbTypeKey, UUID> loadIdsByTmdb(DSLContext tx, List<MediaItem> chunk) {
        List<Long> tmdbIds = chunk.stream()
                .map(MediaItem::tmdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (tmdbIds.isEmpty()) {
            return Map.of();
        }
        List<Record3<Long, UUID, UUID>> rows = tx.select(MEDIA_ITEMS.TMDB_ID, MEDIA_ITEMS.MEDIA_TYPE_ID, MEDIA_ITEMS.ID)
                .from(MEDIA_ITEMS)
                .where(MEDIA_ITEMS.TMDB_ID.in(tmdbIds))
                .fetch();
        Map<TmdbTypeKey, UUID> result = new HashMap<>(rows.size());
        for (Record3<Long, UUID, UUID> row : rows) {
            Long tmdbId = row.value1();
            UUID mediaTypeId = row.value2();
            UUID id = row.value3();
            if (tmdbId != null && mediaTypeId != null && id != null) {
                result.put(new TmdbTypeKey(tmdbId, mediaTypeId), id);
            }
        }
        return result;
    }

    private record TmdbTypeKey(long tmdbId, UUID mediaTypeId) {
    }

    private static Query buildInsertMissingQuery(
            DSLContext tx,
            MediaItem item,
            UUID mediaTypeId,
            OffsetDateTime now
    ) {
        return tx.insertInto(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.ID, item.id().value())
                .set(MEDIA_ITEMS.IMDB_ID, item.imdbId() == null ? null : item.imdbId().value())
                .set(MEDIA_ITEMS.TMDB_ID, item.tmdbId())
                .set(MEDIA_ITEMS.TITLE, item.title())
                .set(MEDIA_ITEMS.ORIGINAL_TITLE, item.originalTitle())
                .set(MEDIA_ITEMS.DIRECTOR, item.director())
                .set(MEDIA_ITEMS.RELEASE_YEAR, item.releaseYear() == null ? null : item.releaseYear().value())
                .set(MEDIA_ITEMS.MEDIA_TYPE_ID, mediaTypeId)
                .set(MEDIA_ITEMS.IMDB_RATING, item.imdbRating() == null ? null : item.imdbRating().value())
                .set(MEDIA_ITEMS.IMDB_VOTES, item.imdbVotes())
                .set(MEDIA_ITEMS.TMDB_RATING, item.tmdbRating() == null ? null : item.tmdbRating().value())
                .set(MEDIA_ITEMS.TMDB_VOTES, item.tmdbVotes())
                .set(MEDIA_ITEMS.RT_CRITIC_SCORE, item.rtCriticScore() == null ? null : item.rtCriticScore().shortValue())
                .set(MEDIA_ITEMS.METACRITIC_SCORE, item.metacriticScore() == null ? null : item.metacriticScore().shortValue())
                .set(MEDIA_ITEMS.RUNTIME_MINS, item.runtimeMinutes())
                .set(MEDIA_ITEMS.POSTER_PATH, item.posterPath())
                .set(MEDIA_ITEMS.ORIGINAL_LANGUAGE, item.originalLanguage())
                .set(MEDIA_ITEMS.ORIGIN_COUNTRY, item.originCountry())
                .set(MEDIA_ITEMS.RATED, item.rated())
                .set(MEDIA_ITEMS.OVERVIEW, item.overview())
                .set(MEDIA_ITEMS.IMDB_URL, item.imdbUrl())
                .set(MEDIA_ITEMS.SOURCE, item.source().name())
                .set(MEDIA_ITEMS.OMDB_ENRICHED_AT, item.omdbEnrichedAt() == null ? null : item.omdbEnrichedAt().atOffset(ZoneOffset.UTC))
                .set(MEDIA_ITEMS.CREATED_AT, now)
                .set(MEDIA_ITEMS.UPDATED_AT, now)
                .onConflictDoNothing();
    }

    private static Query buildUpsertQuery(
            DSLContext tx,
            UUID targetId,
            MediaItem item,
            UUID mediaTypeId,
            OffsetDateTime now
    ) {
        String imdbIdValue = item.imdbId() == null ? null : item.imdbId().value();
        Integer releaseYearValue = item.releaseYear() == null ? null : item.releaseYear().value();
        BigDecimal imdbRatingValue = item.imdbRating() == null ? null : item.imdbRating().value();
        BigDecimal tmdbRatingValue = item.tmdbRating() == null ? null : item.tmdbRating().value();
        Short rtScoreValue = item.rtCriticScore() == null ? null : item.rtCriticScore().shortValue();
        Short metacriticValue = item.metacriticScore() == null ? null : item.metacriticScore().shortValue();
        OffsetDateTime omdbEnrichedAtValue = item.omdbEnrichedAt() == null
                ? null
                : item.omdbEnrichedAt().atOffset(ZoneOffset.UTC);

        return tx.insertInto(MEDIA_ITEMS)
                .set(MEDIA_ITEMS.ID, targetId)
                .set(MEDIA_ITEMS.IMDB_ID, imdbIdValue)
                .set(MEDIA_ITEMS.TMDB_ID, item.tmdbId())
                .set(MEDIA_ITEMS.TITLE, item.title())
                .set(MEDIA_ITEMS.ORIGINAL_TITLE, item.originalTitle())
                .set(MEDIA_ITEMS.DIRECTOR, item.director())
                .set(MEDIA_ITEMS.RELEASE_YEAR, releaseYearValue)
                .set(MEDIA_ITEMS.MEDIA_TYPE_ID, mediaTypeId)
                .set(MEDIA_ITEMS.IMDB_RATING, imdbRatingValue)
                .set(MEDIA_ITEMS.IMDB_VOTES, item.imdbVotes())
                .set(MEDIA_ITEMS.TMDB_RATING, tmdbRatingValue)
                .set(MEDIA_ITEMS.TMDB_VOTES, item.tmdbVotes())
                .set(MEDIA_ITEMS.RT_CRITIC_SCORE, rtScoreValue)
                .set(MEDIA_ITEMS.METACRITIC_SCORE, metacriticValue)
                .set(MEDIA_ITEMS.RUNTIME_MINS, item.runtimeMinutes())
                .set(MEDIA_ITEMS.POSTER_PATH, item.posterPath())
                .set(MEDIA_ITEMS.ORIGINAL_LANGUAGE, item.originalLanguage())
                .set(MEDIA_ITEMS.ORIGIN_COUNTRY, item.originCountry())
                .set(MEDIA_ITEMS.RATED, item.rated())
                .set(MEDIA_ITEMS.OVERVIEW, item.overview())
                .set(MEDIA_ITEMS.IMDB_URL, item.imdbUrl())
                .set(MEDIA_ITEMS.SOURCE, item.source().name())
                .set(MEDIA_ITEMS.OMDB_ENRICHED_AT, omdbEnrichedAtValue)
                .set(MEDIA_ITEMS.CREATED_AT, now)
                .set(MEDIA_ITEMS.UPDATED_AT, now)
                .onConflict(MEDIA_ITEMS.ID)
                .doUpdate()
                .set(MEDIA_ITEMS.IMDB_ID, DSL.coalesce(DSL.val(imdbIdValue), MEDIA_ITEMS.IMDB_ID))
                .set(MEDIA_ITEMS.TMDB_ID, DSL.coalesce(DSL.val(item.tmdbId()), MEDIA_ITEMS.TMDB_ID))
                .set(MEDIA_ITEMS.TITLE, item.title())
                .set(MEDIA_ITEMS.ORIGINAL_TITLE, DSL.coalesce(DSL.val(item.originalTitle()), MEDIA_ITEMS.ORIGINAL_TITLE))
                .set(MEDIA_ITEMS.DIRECTOR, item.director())
                .set(MEDIA_ITEMS.RELEASE_YEAR, DSL.coalesce(DSL.val(releaseYearValue), MEDIA_ITEMS.RELEASE_YEAR))
                .set(MEDIA_ITEMS.MEDIA_TYPE_ID, mediaTypeId)
                .set(MEDIA_ITEMS.IMDB_RATING, DSL.coalesce(DSL.val(imdbRatingValue), MEDIA_ITEMS.IMDB_RATING))
                .set(MEDIA_ITEMS.IMDB_VOTES, DSL.coalesce(DSL.val(item.imdbVotes()), MEDIA_ITEMS.IMDB_VOTES))
                .set(MEDIA_ITEMS.TMDB_RATING, DSL.coalesce(DSL.val(tmdbRatingValue), MEDIA_ITEMS.TMDB_RATING))
                .set(MEDIA_ITEMS.TMDB_VOTES, DSL.coalesce(DSL.val(item.tmdbVotes()), MEDIA_ITEMS.TMDB_VOTES))
                .set(MEDIA_ITEMS.RT_CRITIC_SCORE, DSL.coalesce(DSL.val(rtScoreValue), MEDIA_ITEMS.RT_CRITIC_SCORE))
                .set(MEDIA_ITEMS.METACRITIC_SCORE, DSL.coalesce(DSL.val(metacriticValue), MEDIA_ITEMS.METACRITIC_SCORE))
                .set(MEDIA_ITEMS.RUNTIME_MINS, DSL.coalesce(DSL.val(item.runtimeMinutes()), MEDIA_ITEMS.RUNTIME_MINS))
                .set(MEDIA_ITEMS.POSTER_PATH, DSL.coalesce(DSL.val(item.posterPath()), MEDIA_ITEMS.POSTER_PATH))
                .set(MEDIA_ITEMS.ORIGINAL_LANGUAGE, DSL.coalesce(DSL.val(item.originalLanguage()), MEDIA_ITEMS.ORIGINAL_LANGUAGE))
                .set(MEDIA_ITEMS.ORIGIN_COUNTRY, DSL.coalesce(DSL.val(item.originCountry()), MEDIA_ITEMS.ORIGIN_COUNTRY))
                .set(MEDIA_ITEMS.RATED, DSL.coalesce(DSL.val(item.rated()), MEDIA_ITEMS.RATED))
                .set(MEDIA_ITEMS.OVERVIEW, DSL.coalesce(DSL.val(item.overview()), MEDIA_ITEMS.OVERVIEW))
                .set(MEDIA_ITEMS.IMDB_URL, DSL.coalesce(DSL.val(item.imdbUrl()), MEDIA_ITEMS.IMDB_URL))
                .set(MEDIA_ITEMS.SOURCE, item.source().name())
                .set(MEDIA_ITEMS.OMDB_ENRICHED_AT, DSL.coalesce(DSL.val(omdbEnrichedAtValue), MEDIA_ITEMS.OMDB_ENRICHED_AT))
                .set(MEDIA_ITEMS.UPDATED_AT, now);
    }

    private static UUID requireMediaTypeId(Map<String, UUID> mediaTypeIds, MediaType mediaType) {
        UUID id = mediaTypeIds.get(mediaType.name());
        if (id == null) {
            throw new IllegalStateException("Missing seeded media_types row for " + mediaType.name());
        }
        return id;
    }

    private static UUID requireGenreId(Map<String, UUID> genreIds, Genre genre) {
        UUID id = genreIds.get(genre.name());
        if (id == null) {
            throw new IllegalStateException("Missing seeded genres row for " + genre.name());
        }
        return id;
    }

    private static void executeBatched(DSLContext tx, List<Query> queries, int batchSize) {
        for (int start = 0; start < queries.size(); start += batchSize) {
            int end = Math.min(start + batchSize, queries.size());
            tx.batch(queries.subList(start, end)).execute();
        }
    }
}
