package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public interface CommunityTagRepository {
    enum ModerationStatusFilter {
        ALL,
        ACTIVE,
        BLOCKED,
        NEGATIVE;

        public static ModerationStatusFilter fromParam(String raw) {
            if (raw == null || raw.isBlank()) {
                return ALL;
            }
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid status filter: " + raw);
            }
        }
    }

    record TagSearchOption(
            TagSlug slug,
            String label,
            TagOrigin origin,
            boolean curated,
            int usageCount
    ) {
    }

    record VoteMutationResult(
            TagSlug slug,
            int voteScore,
            short userVote,
            boolean removed,
            boolean hidden
    ) {
    }

    record AdminCommunityTagSummary(
            TagSlug slug,
            String label,
            TagOrigin origin,
            boolean curated,
            boolean blocked,
            String createdByUsername,
            int titleCount,
            int totalVoteScore,
            int negativeTitleCount,
            int watchlistCount
    ) {
    }

    record AdminTitleTagLink(
            MediaId mediaId,
            String mediaTitle,
            Integer mediaReleaseYear,
            TagSlug tagSlug,
            String tagLabel,
            TagOrigin tagOrigin,
            TagOrigin addedBy,
            int voteScore
    ) {
    }

    record AdminModerationPage(
            List<AdminCommunityTagSummary> tags,
            long totalTags,
            List<AdminTitleTagLink> assignments,
            long totalAssignments
    ) {
    }

    record MergeTagsResult(
            TagSlug sourceSlug,
            TagSlug targetSlug,
            int movedTitleLinks,
            int movedVotes,
            int movedWatchlistLinks
    ) {
    }

    Optional<Tag> findBySlug(TagSlug slug);

    List<CommunityTag> findVisibleByMediaId(MediaId mediaId);

    Map<TagSlug, Short> findUserVotesForMedia(UserId userId, MediaId mediaId);

    List<CommunityTag> findUserDownvotedHiddenByMediaId(UserId userId, MediaId mediaId);

    List<TagSearchOption> searchCommunityTags(String query, int limit);

    int countUserAttachedTags(MediaId mediaId);

    int countTagsCreatedByUser(UserId userId);

    CommunityTag attachAndUpvote(UserId actorId, MediaId mediaId, TagSlug slug, String label, Instant now);

    VoteMutationResult castOrClearVote(UserId actorId, MediaId mediaId, TagSlug slug, short vote, Instant now);

    void deleteAllVotesByUserAndAdjustScores(UserId userId);

    AdminModerationPage listModerationQueue(
            TagOrigin optionalOrigin,
            ModerationStatusFilter statusFilter,
            String query,
            int limit,
            int offset
    );

    boolean unlinkTagFromTitle(MediaId mediaId, TagSlug slug);

    Tag setTagBlocked(TagSlug slug, boolean blocked);

    void deleteTagGlobally(TagSlug slug);

    MergeTagsResult mergeTags(TagSlug sourceSlug, TagSlug targetSlug);
}
