package com.imdbselector.application.usecase.tag;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.CommunityTagRepository.VoteMutationResult;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class VoteCommunityTagUseCase {
    public record Result(
            String slug,
            int voteScore,
            short userVote,
            boolean removed,
            boolean hidden,
            List<TitleTagView> tags
    ) {
    }

    private final MediaItemRepository mediaItemRepository;
    private final CommunityTagRepository communityTagRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public VoteCommunityTagUseCase(
            MediaItemRepository mediaItemRepository,
            CommunityTagRepository communityTagRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        this.communityTagRepository = Objects.requireNonNull(
                communityTagRepository, "communityTagRepository must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public Result execute(UserId actorId, MediaId mediaId, String rawSlug, short vote) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        if (vote != -1 && vote != 0 && vote != 1) {
            throw new IllegalArgumentException("Vote must be -1, 0, or 1");
        }
        TagSlug slug = TagSlug.of(rawSlug);
        Instant now = clock.instant();

        return transactionPort.inTransaction(() -> {
            if (mediaItemRepository.findByIds(List.of(mediaId)).isEmpty()) {
                throw new ResourceNotFoundException("Media item not found: " + mediaId.value());
            }
            Tag tag = communityTagRepository.findBySlug(slug)
                    .orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + slug.value()));
            if (tag.blocked()) {
                throw new IllegalArgumentException("This tag is not allowed");
            }

            VoteMutationResult mutation = communityTagRepository.castOrClearVote(actorId, mediaId, slug, vote, now);
            List<TitleTagView> allTags = TitleTagSnapshotHelper.buildForTitle(
                    communityTagRepository, mediaId, actorId);
            return new Result(
                    mutation.slug().value(),
                    mutation.voteScore(),
                    mutation.userVote(),
                    mutation.removed(),
                    mutation.hidden(),
                    allTags
            );
        });
    }
}
