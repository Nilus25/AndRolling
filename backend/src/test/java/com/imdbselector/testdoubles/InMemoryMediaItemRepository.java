package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ReleaseYear;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class InMemoryMediaItemRepository implements MediaItemRepository {
    private final Map<MediaId, MediaItem> store = new LinkedHashMap<>();

    public InMemoryMediaItemRepository(List<MediaItem> initialItems) {
        upsertAuthoritative(initialItems);
    }

    public InMemoryMediaItemRepository() {
    }

    @Override
    public Optional<MediaItem> findById(MediaId id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<MediaItem> findByIds(Collection<MediaId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream().map(store::get).filter(Objects::nonNull).toList();
    }

    @Override
    public Optional<MediaItem> findByImdbId(ImdbId imdbId) {
        if (imdbId == null) {
            return Optional.empty();
        }
        return store.values().stream()
                .filter(item -> imdbId.equals(item.imdbId()))
                .findFirst();
    }

    @Override
    public List<MediaItem> findByImdbIds(Collection<ImdbId> imdbIds) {
        if (imdbIds == null || imdbIds.isEmpty()) {
            return List.of();
        }
        Set<ImdbId> target = Set.copyOf(imdbIds);
        return store.values().stream()
                .filter(item -> item.imdbId() != null && target.contains(item.imdbId()))
                .toList();
    }

    @Override
    public Optional<MediaItem> findByTmdbId(long tmdbId) {
        return store.values().stream()
                .filter(item -> item.tmdbId() != null && item.tmdbId() == tmdbId)
                .findFirst();
    }

    @Override
    public List<MediaItem> findByTmdbIds(Collection<Long> tmdbIds) {
        if (tmdbIds == null || tmdbIds.isEmpty()) {
            return List.of();
        }
        Set<Long> target = Set.copyOf(tmdbIds);
        return store.values().stream()
                .filter(item -> item.tmdbId() != null && target.contains(item.tmdbId()))
                .toList();
    }

    @Override
    public List<MediaItem> findByLowerTitles(Collection<String> lowerTitles) {
        if (lowerTitles == null || lowerTitles.isEmpty()) {
            return List.of();
        }
        Set<String> targets = lowerTitles.stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toSet());
        return store.values().stream()
                .filter(item -> matchesAnyLower(item, targets))
                .toList();
    }

    private static boolean matchesAnyLower(MediaItem item, Set<String> targets) {
        if (item.title() != null && targets.contains(item.title().trim().toLowerCase(java.util.Locale.ROOT))) {
            return true;
        }
        return item.originalTitle() != null
                && targets.contains(item.originalTitle().trim().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public void insertMissing(List<MediaItem> items) {
        if (items == null) {
            return;
        }
        for (MediaItem item : items) {
            boolean existsById = store.containsKey(item.id());
            boolean existsByImdb = item.imdbId() != null && findByImdbId(item.imdbId()).isPresent();
            boolean existsByTmdb = item.tmdbId() != null && findByTmdbId(item.tmdbId()).isPresent();
            if (!existsById && !existsByImdb && !existsByTmdb) {
                store.put(item.id(), item);
            }
        }
    }

    @Override
    public void upsertAuthoritative(List<MediaItem> items) {
        if (items == null) {
            return;
        }
        for (MediaItem item : items) {
            MediaId targetId = resolveCanonicalId(item);
            MediaItem normalized = targetId.equals(item.id())
                    ? item
                    : MediaItem.builder(targetId, item.title(), item.mediaType())
                            .imdbId(item.imdbId())
                            .tmdbId(item.tmdbId())
                            .originalTitle(item.originalTitle())
                            .director(item.director())
                            .releaseYear(item.releaseYear())
                            .imdbRating(item.imdbRating())
                            .imdbVotes(item.imdbVotes())
                            .tmdbRating(item.tmdbRating())
                            .tmdbVotes(item.tmdbVotes())
                            .rtCriticScore(item.rtCriticScore())
                            .metacriticScore(item.metacriticScore())
                            .runtimeMinutes(item.runtimeMinutes())
                            .posterPath(item.posterPath())
                            .originalLanguage(item.originalLanguage())
                            .originCountry(item.originCountry())
                            .rated(item.rated())
                            .overview(item.overview())
                            .imdbUrl(item.imdbUrl())
                            .genres(item.genres())
                            .source(item.source())
                            .omdbEnrichedAt(item.omdbEnrichedAt())
                            .appRating(item.appRating())
                            .appRatingCount(item.appRatingCount())
                            .backdropPath(item.backdropPath())
                            .tagline(item.tagline())
                            .trailer(item.trailer())
                            .popularity(item.popularity())
                            .seriesRun(item.seriesRun())
                            .awardsText(item.awardsText())
                            .franchise(item.franchise())
                            .tmdbEnrichedAt(item.tmdbEnrichedAt())
                            .tmdbExpiresAt(item.tmdbExpiresAt())
                            .build();
            store.put(targetId, normalized);
        }
    }

    @Override
    public List<Genre> findDistinctGenres() {
        return store.values().stream()
                .flatMap(item -> item.genres().stream())
                .distinct()
                .sorted(Comparator.comparing(Genre::label))
                .toList();
    }

    @Override
    public List<MediaType> findDistinctMediaTypes() {
        return store.values().stream()
                .map(MediaItem::mediaType)
                .distinct()
                .sorted(Comparator.comparing(MediaType::label))
                .toList();
    }

    @Override
    public Optional<Integer> findMinReleaseYear() {
        return store.values().stream()
                .map(MediaItem::releaseYear)
                .filter(Objects::nonNull)
                .map(ReleaseYear::value)
                .min(Integer::compareTo);
    }

    @Override
    public List<MediaItem> findItemsNeedingTmdbBackfill(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return store.values().stream()
                .filter(item -> item.tmdbId() == null && item.imdbId() != null)
                .limit(limit)
                .toList();
    }

    @Override
    public List<MediaItem> findItemsNeedingOmdbEnrichment(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return store.values().stream()
                .filter(item -> item.omdbEnrichedAt() == null && item.imdbId() != null)
                .limit(limit)
                .toList();
    }

    @Override
    public long countAll() {
        return store.size();
    }

    private MediaId resolveCanonicalId(MediaItem item) {
        if (store.containsKey(item.id())) {
            return item.id();
        }
        if (item.imdbId() != null) {
            Optional<MediaItem> byImdb = findByImdbId(item.imdbId());
            if (byImdb.isPresent()) {
                return byImdb.get().id();
            }
        }
        if (item.tmdbId() != null) {
            Optional<MediaItem> byTmdb = findByTmdbId(item.tmdbId());
            if (byTmdb.isPresent()) {
                return byTmdb.get().id();
            }
        }
        return item.id();
    }
}
