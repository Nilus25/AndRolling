package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class InMemoryWatchlistRoomRepository implements WatchlistRoomRepository {
    private final Map<WatchlistSuggestionId, WatchlistSuggestion> suggestions = new LinkedHashMap<>();
    private final Map<WatchlistSuggestionId, Map<UserId, Instant>> votesBySuggestion = new HashMap<>();
    private final Map<WatchlistCommentId, WatchlistComment> comments = new LinkedHashMap<>();

    @Override
    public List<WatchlistSuggestion> findSuggestionsByWatchlist(
            WatchlistId watchlistId,
            SuggestionStatus statusFilter,
            int limit,
            int offset
    ) {
        return suggestions.values().stream()
                .filter(s -> s.watchlistId().equals(watchlistId))
                .filter(s -> statusFilter == null || s.status() == statusFilter)
                .sorted(Comparator.comparingInt((WatchlistSuggestion s) -> statusRank(s.status()))
                        .thenComparing(Comparator.comparingInt(WatchlistSuggestion::voteCount).reversed())
                        .thenComparing(Comparator.comparing(WatchlistSuggestion::createdAt).reversed()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public int countSuggestionsByWatchlist(WatchlistId watchlistId, SuggestionStatus statusFilter) {
        return (int) suggestions.values().stream()
                .filter(s -> s.watchlistId().equals(watchlistId))
                .filter(s -> statusFilter == null || s.status() == statusFilter)
                .count();
    }

    @Override
    public Map<WatchlistId, Integer> countPendingSuggestionsByWatchlists(Collection<WatchlistId> watchlistIds) {
        Map<WatchlistId, Integer> counts = new HashMap<>();
        if (watchlistIds == null) {
            return counts;
        }
        Set<WatchlistId> allowed = new HashSet<>(watchlistIds);
        for (WatchlistSuggestion suggestion : suggestions.values()) {
            if (suggestion.isPending() && allowed.contains(suggestion.watchlistId())) {
                counts.merge(suggestion.watchlistId(), 1, Integer::sum);
            }
        }
        return counts;
    }

    @Override
    public int countPendingSuggestionsByUserAndWatchlist(UserId authorUserId, WatchlistId watchlistId) {
        return (int) suggestions.values().stream()
                .filter(s -> s.watchlistId().equals(watchlistId)
                        && s.authorUserId().equals(authorUserId)
                        && s.isPending())
                .count();
    }

    @Override
    public boolean existsPendingSuggestion(WatchlistId watchlistId, MediaId mediaId) {
        return suggestions.values().stream()
                .anyMatch(s -> s.watchlistId().equals(watchlistId)
                        && s.mediaId().equals(mediaId)
                        && s.isPending());
    }

    @Override
    public Optional<WatchlistSuggestion> findSuggestionById(WatchlistSuggestionId id) {
        return Optional.ofNullable(suggestions.get(id));
    }

    @Override
    public WatchlistSuggestion saveSuggestion(WatchlistSuggestion suggestion) {
        suggestions.put(suggestion.id(), suggestion);
        return suggestion;
    }

    @Override
    public void deleteSuggestion(WatchlistSuggestionId id) {
        votesBySuggestion.remove(id);
        suggestions.remove(id);
    }

    @Override
    public List<WatchlistSuggestion> findSuggestionsByAuthor(UserId authorUserId, int limit, int offset) {
        return suggestions.values().stream()
                .filter(s -> s.authorUserId().equals(authorUserId))
                .sorted(Comparator.comparing(WatchlistSuggestion::createdAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public List<WatchlistSuggestion> findRecentSuggestionsForAdmin(
            WatchlistId optionalWatchlistId,
            SuggestionStatus optionalStatus,
            int limit,
            int offset
    ) {
        return suggestions.values().stream()
                .filter(s -> optionalWatchlistId == null || s.watchlistId().equals(optionalWatchlistId))
                .filter(s -> optionalStatus == null || s.status() == optionalStatus)
                .sorted(Comparator.comparing(WatchlistSuggestion::createdAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public Set<WatchlistSuggestionId> findVotedSuggestionIds(UserId userId, Collection<WatchlistSuggestionId> suggestionIds) {
        Set<WatchlistSuggestionId> result = new HashSet<>();
        if (userId == null || suggestionIds == null) {
            return result;
        }
        for (WatchlistSuggestionId id : suggestionIds) {
            Map<UserId, Instant> voters = votesBySuggestion.get(id);
            if (voters != null && voters.containsKey(userId)) {
                result.add(id);
            }
        }
        return result;
    }

    @Override
    public List<UserSuggestionVoteRecord> findVotesByUser(UserId userId, int limit, int offset) {
        List<UserSuggestionVoteRecord> result = new ArrayList<>();
        for (Map.Entry<WatchlistSuggestionId, Map<UserId, Instant>> entry : votesBySuggestion.entrySet()) {
            Instant votedAt = entry.getValue().get(userId);
            if (votedAt != null) {
                WatchlistSuggestion s = suggestions.get(entry.getKey());
                if (s != null) {
                    result.add(new UserSuggestionVoteRecord(s.id(), s.watchlistId(), s.mediaId(), votedAt));
                }
            }
        }
        return result.stream()
                .sorted(Comparator.comparing(UserSuggestionVoteRecord::votedAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public VoteToggleResult toggleVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now) {
        WatchlistSuggestion existing = suggestions.get(suggestionId);
        if (existing == null) {
            throw new ResourceNotFoundException("Suggestion not found: " + suggestionId.value());
        }
        Map<UserId, Instant> voters = votesBySuggestion.computeIfAbsent(suggestionId, k -> new HashMap<>());
        boolean voted;
        int nextCount;
        if (voters.remove(userId) != null) {
            voted = false;
            nextCount = Math.max(0, existing.voteCount() - 1);
        } else {
            voters.put(userId, now);
            voted = true;
            nextCount = existing.voteCount() + 1;
        }
        suggestions.put(suggestionId, existing.withVoteCount(nextCount));
        return new VoteToggleResult(voted, nextCount);
    }

    @Override
    public boolean ensureVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now) {
        WatchlistSuggestion existing = suggestions.get(suggestionId);
        if (existing == null) {
            return false;
        }
        Map<UserId, Instant> voters = votesBySuggestion.computeIfAbsent(suggestionId, k -> new HashMap<>());
        if (voters.putIfAbsent(userId, now) == null) {
            suggestions.put(suggestionId, existing.withVoteCount(existing.voteCount() + 1));
            return true;
        }
        return false;
    }

    @Override
    public List<WatchlistComment> findCommentsByWatchlist(WatchlistId watchlistId, int limit, int offset) {
        return comments.values().stream()
                .filter(c -> c.watchlistId().equals(watchlistId))
                .sorted(Comparator.comparing(WatchlistComment::createdAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public int countCommentsByWatchlist(WatchlistId watchlistId) {
        return (int) comments.values().stream()
                .filter(c -> c.watchlistId().equals(watchlistId))
                .count();
    }

    @Override
    public boolean existsCommentByAuthorAndBody(WatchlistId watchlistId, UserId authorUserId, String body) {
        return comments.values().stream()
                .anyMatch(c -> c.watchlistId().equals(watchlistId)
                        && c.authorUserId().equals(authorUserId)
                        && c.body().value().equals(body));
    }

    @Override
    public Optional<WatchlistComment> findCommentById(WatchlistCommentId id) {
        return Optional.ofNullable(comments.get(id));
    }

    @Override
    public WatchlistComment saveComment(WatchlistComment comment) {
        comments.put(comment.id(), comment);
        return comment;
    }

    @Override
    public void deleteComment(WatchlistCommentId id) {
        comments.remove(id);
    }

    @Override
    public List<WatchlistComment> findCommentsByAuthor(UserId authorUserId, int limit, int offset) {
        return comments.values().stream()
                .filter(c -> c.authorUserId().equals(authorUserId))
                .sorted(Comparator.comparing(WatchlistComment::createdAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public List<WatchlistComment> findRecentCommentsForAdmin(WatchlistId optionalWatchlistId, int limit, int offset) {
        return comments.values().stream()
                .filter(c -> optionalWatchlistId == null || c.watchlistId().equals(optionalWatchlistId))
                .sorted(Comparator.comparing(WatchlistComment::createdAt).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public void deleteAllByWatchlistId(WatchlistId watchlistId) {
        List<WatchlistSuggestionId> toRemove = suggestions.values().stream()
                .filter(s -> s.watchlistId().equals(watchlistId))
                .map(WatchlistSuggestion::id)
                .toList();
        for (WatchlistSuggestionId id : toRemove) {
            votesBySuggestion.remove(id);
            suggestions.remove(id);
        }
        comments.values().removeIf(c -> c.watchlistId().equals(watchlistId));
    }

    @Override
    public void deleteAllByUserAndAdjustVoteCounts(UserId userId) {
        for (Map.Entry<WatchlistSuggestionId, Map<UserId, Instant>> entry : votesBySuggestion.entrySet()) {
            if (entry.getValue().remove(userId) != null) {
                WatchlistSuggestion existing = suggestions.get(entry.getKey());
                if (existing != null) {
                    suggestions.put(entry.getKey(), existing.withVoteCount(Math.max(0, existing.voteCount() - 1)));
                }
            }
        }
        List<WatchlistSuggestionId> authoredIds = suggestions.values().stream()
                .filter(s -> s.authorUserId().equals(userId))
                .map(WatchlistSuggestion::id)
                .toList();
        for (WatchlistSuggestionId id : authoredIds) {
            votesBySuggestion.remove(id);
            suggestions.remove(id);
        }
        comments.values().removeIf(c -> c.authorUserId().equals(userId));
    }

    private static int statusRank(SuggestionStatus status) {
        return switch (status) {
            case PENDING -> 0;
            case ACCEPTED -> 1;
            case DISMISSED -> 2;
        };
    }
}
