package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface WatchlistRoomRepository {
    record VoteToggleResult(boolean voted, int voteCount) {
    }

    record UserSuggestionVoteRecord(
            WatchlistSuggestionId suggestionId,
            WatchlistId watchlistId,
            MediaId mediaId,
            Instant votedAt
    ) {
    }

    List<WatchlistSuggestion> findSuggestionsByWatchlist(
            WatchlistId watchlistId,
            SuggestionStatus statusFilter,
            int limit,
            int offset
    );

    int countSuggestionsByWatchlist(WatchlistId watchlistId, SuggestionStatus statusFilter);

    Map<WatchlistId, Integer> countPendingSuggestionsByWatchlists(Collection<WatchlistId> watchlistIds);

    int countPendingSuggestionsByUserAndWatchlist(UserId authorUserId, WatchlistId watchlistId);

    boolean existsPendingSuggestion(WatchlistId watchlistId, MediaId mediaId);

    Optional<WatchlistSuggestion> findSuggestionById(WatchlistSuggestionId id);

    WatchlistSuggestion saveSuggestion(WatchlistSuggestion suggestion);

    void deleteSuggestion(WatchlistSuggestionId id);

    List<WatchlistSuggestion> findSuggestionsByAuthor(UserId authorUserId, int limit, int offset);

    List<WatchlistSuggestion> findRecentSuggestionsForAdmin(
            WatchlistId optionalWatchlistId,
            SuggestionStatus optionalStatus,
            int limit,
            int offset
    );

    Set<WatchlistSuggestionId> findVotedSuggestionIds(UserId userId, Collection<WatchlistSuggestionId> suggestionIds);

    List<UserSuggestionVoteRecord> findVotesByUser(UserId userId, int limit, int offset);

    VoteToggleResult toggleVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now);

    boolean ensureVoteAndUpdateCount(WatchlistSuggestionId suggestionId, UserId userId, Instant now);

    List<WatchlistComment> findCommentsByWatchlist(WatchlistId watchlistId, int limit, int offset);

    int countCommentsByWatchlist(WatchlistId watchlistId);

    boolean existsCommentByAuthorAndBody(WatchlistId watchlistId, UserId authorUserId, String body);

    Optional<WatchlistComment> findCommentById(WatchlistCommentId id);

    WatchlistComment saveComment(WatchlistComment comment);

    void deleteComment(WatchlistCommentId id);

    List<WatchlistComment> findCommentsByAuthor(UserId authorUserId, int limit, int offset);

    List<WatchlistComment> findRecentCommentsForAdmin(WatchlistId optionalWatchlistId, int limit, int offset);

    void deleteAllByWatchlistId(WatchlistId watchlistId);

    void deleteAllByUserAndAdjustVoteCounts(UserId userId);
}
