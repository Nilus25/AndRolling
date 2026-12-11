package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdFilmEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdListExport;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistName;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class LetterboxdWatchlistApplier {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistTagRepository tagRepository;

    LetterboxdWatchlistApplier(
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository
    ) {
        this.watchlistRepository = watchlistRepository;
        this.tagRepository = tagRepository;
    }

    record WatchlistApplyCounts(int created, int updated, int itemsLinked) {
    }

    private record WatchlistResult(int created, int updated, int itemsLinked) {
    }

    WatchlistApplyCounts applyWatchlists(
            UserId actorId,
            LetterboxdArchive archive,
            LetterboxdImportOptions options,
            Map<String, MediaItem> resolvedByFilmKey,
            Instant now
    ) {
        Map<String, Watchlist> existingByLowerName = new LinkedHashMap<>();
        for (Watchlist existing : watchlistRepository.findByOwner(actorId)) {
            if (!existing.isDeleted()) {
                existingByLowerName.putIfAbsent(existing.name().trim().toLowerCase(Locale.ROOT), existing);
            }
        }

        int created = 0;
        int updated = 0;
        int itemsLinked = 0;

        if (options.importWatchlist() && !archive.watchlist().isEmpty()) {
            WatchlistResult res = upsertWatchlist(
                    actorId,
                    options.watchlistName(),
                    archive.watchlist(),
                    List.of(),
                    false,
                    options.overwriteConflicts(),
                    resolvedByFilmKey,
                    existingByLowerName,
                    now
            );
            created += res.created;
            updated += res.updated;
            itemsLinked += res.itemsLinked;
        }

        Set<String> selectedSlugs = options.selectedListSlugs() == null
                ? null
                : new LinkedHashSet<>(options.selectedListSlugs());
        for (LetterboxdListExport list : archive.lists()) {
            if (selectedSlugs != null && !selectedSlugs.contains(list.slug())) {
                continue;
            }
            if (list.items().isEmpty()) {
                continue;
            }
            WatchlistResult res = upsertWatchlist(
                    actorId,
                    list.name(),
                    list.items(),
                    list.tags(),
                    options.importListTags(),
                    options.overwriteConflicts(),
                    resolvedByFilmKey,
                    existingByLowerName,
                    now
            );
            created += res.created;
            updated += res.updated;
            itemsLinked += res.itemsLinked;
        }
        return new WatchlistApplyCounts(created, updated, itemsLinked);
    }

    private WatchlistResult upsertWatchlist(
            UserId actorId,
            String rawName,
            List<LetterboxdFilmEntry> sourceItems,
            List<String> rawTags,
            boolean importTags,
            boolean overwriteConflicts,
            Map<String, MediaItem> resolvedByFilmKey,
            Map<String, Watchlist> existingByLowerName,
            Instant now
    ) {
        List<MediaId> mediaIds = new ArrayList<>();
        Set<MediaId> seenIds = new LinkedHashSet<>();
        for (LetterboxdFilmEntry entry : sourceItems) {
            String key = LetterboxdTitleMatcher.canonicalKey(entry.title(), entry.releaseYear(), entry.letterboxdUri());
            MediaItem resolved = resolvedByFilmKey.get(key);
            if (resolved != null && seenIds.add(resolved.id())) {
                mediaIds.add(resolved.id());
            }
        }
        if (mediaIds.isEmpty()) {
            return new WatchlistResult(0, 0, 0);
        }

        String safeName = clampWatchlistName(rawName);
        String nameKey = safeName.toLowerCase(Locale.ROOT);
        Watchlist existing = existingByLowerName.get(nameKey);

        Watchlist target;
        int created = 0;
        int updated = 0;
        int itemsLinked = 0;

        if (existing == null) {
            target = Watchlist.create(actorId, safeName, mediaIds, now);
            target = watchlistRepository.save(target);
            existingByLowerName.put(nameKey, target);
            created = 1;
            itemsLinked = mediaIds.size();
        } else {
            boolean changed = false;
            if (overwriteConflicts) {
                if (!existing.mediaItemIds().equals(mediaIds)) {
                    existing.replaceItems(mediaIds, now);
                    changed = true;
                    itemsLinked = mediaIds.size();
                }
            } else {
                for (MediaId mediaId : mediaIds) {
                    if (existing.addItem(mediaId, now)) {
                        changed = true;
                        itemsLinked++;
                    }
                }
            }
            if (changed) {
                watchlistRepository.save(existing);
                updated = 1;
            }
            target = existing;
        }

        if (importTags && tagRepository != null && rawTags != null && !rawTags.isEmpty()) {
            List<TagSlug> slugs = normalizeTags(rawTags);
            if (!slugs.isEmpty()) {
                for (int i = 0; i < slugs.size(); i++) {
                    TagSlug slug = slugs.get(i);
                    String label = i < rawTags.size() && rawTags.get(i) != null && !rawTags.get(i).isBlank()
                            ? rawTags.get(i).trim()
                            : slug.value();
                    tagRepository.ensureTagExists(slug, label.length() > 64 ? label.substring(0, 64) : label);
                }
                tagRepository.replaceTags(target.id(), slugs);
            }
        }
        return new WatchlistResult(created, updated, itemsLinked);
    }

    private static List<TagSlug> normalizeTags(Collection<String> rawTags) {
        List<TagSlug> slugs = new ArrayList<>();
        Set<TagSlug> seen = new LinkedHashSet<>();
        for (String raw : rawTags) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String sanitized = raw.trim().toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9-]+", "-")
                    .replaceAll("^-+|-+$", "");
            if (sanitized.isEmpty()) {
                continue;
            }
            if (sanitized.length() > TagSlug.MAX_LENGTH) {
                sanitized = sanitized.substring(0, TagSlug.MAX_LENGTH);
            }
            try {
                TagSlug slug = TagSlug.of(sanitized);
                if (seen.add(slug)) {
                    slugs.add(slug);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return slugs;
    }

    private static String clampWatchlistName(String raw) {
        String trimmed = raw == null || raw.isBlank() ? LetterboxdImportOptions.DEFAULT_WATCHLIST_NAME : raw.trim();
        trimmed = trimmed.replaceAll("\\p{Cntrl}", " ").trim();
        if (trimmed.isEmpty()) {
            trimmed = LetterboxdImportOptions.DEFAULT_WATCHLIST_NAME;
        }
        if (trimmed.length() > WatchlistName.MAX_LENGTH) {
            trimmed = trimmed.substring(0, WatchlistName.MAX_LENGTH).trim();
        }
        return WatchlistName.of(trimmed).value();
    }
}
