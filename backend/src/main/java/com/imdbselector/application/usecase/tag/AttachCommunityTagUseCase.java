package com.imdbselector.application.usecase.tag;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class AttachCommunityTagUseCase {
    public static final int MAX_USER_TAGS_PER_TITLE = 30;
    public static final int MAX_CREATED_TAGS_PER_USER = 500;

    public record Result(
            TitleTagView tag,
            List<TitleTagView> tags
    ) {
    }

    private final MediaItemRepository mediaItemRepository;
    private final CommunityTagRepository communityTagRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public AttachCommunityTagUseCase(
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

    public Result execute(UserId actorId, MediaId mediaId, String rawSlug, String rawLabel) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");

        TagSlug targetSlug;
        String resolvedLabel;
        if (rawSlug != null && !rawSlug.isBlank()) {
            targetSlug = TagSlug.of(rawSlug);
            resolvedLabel = (rawLabel != null && !rawLabel.isBlank())
                    ? Tag.normalizeUserLabel(rawLabel)
                    : null;
        } else if (rawLabel != null && !rawLabel.isBlank()) {
            resolvedLabel = Tag.normalizeUserLabel(rawLabel);
            targetSlug = Tag.slugFromLabel(resolvedLabel);
        } else {
            throw new IllegalArgumentException("Either tag slug or tag label must be provided");
        }

        Instant now = clock.instant();
        return transactionPort.inTransaction(() -> {
            if (mediaItemRepository.findByIds(List.of(mediaId)).isEmpty()) {
                throw new ResourceNotFoundException("Media item not found: " + mediaId.value());
            }

            Optional<Tag> existingTag = communityTagRepository.findBySlug(targetSlug);
            if (existingTag.isPresent()) {
                Tag tag = existingTag.get();
                if (tag.blocked()) {
                    throw new IllegalArgumentException("This tag is not allowed");
                }
            } else {
                if (resolvedLabel == null) {
                    throw new ResourceNotFoundException("Tag not found: " + targetSlug.value());
                }
                int userCreatedCount = communityTagRepository.countTagsCreatedByUser(actorId);
                if (userCreatedCount >= MAX_CREATED_TAGS_PER_USER) {
                    throw new IllegalArgumentException("You have reached the maximum number of custom tags");
                }
            }

            boolean alreadyAttached = communityTagRepository.findVisibleByMediaId(mediaId).stream()
                    .anyMatch(ct -> ct.tag().slug().equals(targetSlug))
                    || communityTagRepository.findUserDownvotedHiddenByMediaId(actorId, mediaId).stream()
                            .anyMatch(ct -> ct.tag().slug().equals(targetSlug));
            if (!alreadyAttached) {
                int userAttachedCount = communityTagRepository.countUserAttachedTags(mediaId);
                if (userAttachedCount >= MAX_USER_TAGS_PER_TITLE) {
                    throw new IllegalArgumentException(
                            "This title has reached the maximum of " + MAX_USER_TAGS_PER_TITLE + " community tags");
                }
            }

            String effectiveLabel = existingTag.map(Tag::label).orElse(resolvedLabel);
            CommunityTag attached = communityTagRepository.attachAndUpvote(
                    actorId, mediaId, targetSlug, effectiveLabel, now);
            List<TitleTagView> allTags = TitleTagSnapshotHelper.buildForTitle(
                    communityTagRepository, mediaId, actorId);
            TitleTagView attachedView = allTags.stream()
                    .filter(view -> view.slug().equals(attached.tag().slug().value()))
                    .findFirst()
                    .orElseGet(() -> new TitleTagView(
                            attached.tag().slug().value(),
                            attached.tag().label(),
                            attached.tag().origin(),
                            attached.voteScore(),
                            (short) 1,
                            attached.voteScore() < 0
                    ));
            return new Result(attachedView, allTags);
        });
    }
}
