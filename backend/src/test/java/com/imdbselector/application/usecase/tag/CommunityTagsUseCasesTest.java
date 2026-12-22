package com.imdbselector.application.usecase.tag;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.usecase.admin.DeleteCommunityTagAdminUseCase;
import com.imdbselector.application.usecase.admin.ListCommunityTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.MergeCommunityTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.SetTagBlockedAdminUseCase;
import com.imdbselector.application.usecase.admin.UnlinkTitleTagAdminUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommunityTagsUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryUserRepository userRepo;
    private InMemoryMediaItemRepository mediaRepo;
    private StubCommunityTagRepository tagRepo;
    private NoopTransactionPort tx;
    private User user;
    private User admin;
    private MediaItem media;

    @BeforeEach
    void setUp() {
        userRepo = new InMemoryUserRepository();
        mediaRepo = new InMemoryMediaItemRepository();
        tagRepo = new StubCommunityTagRepository();
        tx = new NoopTransactionPort();

        user = User.register("alice", "hash", NOW);
        admin = User.builder(UserId.random(), "boss")
                .passwordHash("hash")
                .createdAt(NOW)
                .role(UserRole.ADMIN)
                .build();
        userRepo.save(user);
        userRepo.save(admin);

        media = MediaItem.builder(MediaId.random(), "Blade Runner", MediaType.MOVIE)
                .director("Ridley Scott")
                .releaseYear(new ReleaseYear(1982))
                .genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.TMDB)
                .build();
        mediaRepo.upsertAuthoritative(List.of(media));
    }

    @Test
    void normalizesUserTagLabelsAndSlugsSafely() {
        assertThat(Tag.normalizeUserLabel("  Slow\t\nBurn  ")).isEqualTo("Slow Burn");
        assertThat(Tag.slugFromLabel("Café Noir!")).isEqualTo(TagSlug.of("cafe-noir"));

        assertThatThrownBy(() -> Tag.normalizeUserLabel("a"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Tag.normalizeUserLabel("!!!"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Tag.normalizeUserLabel("x".repeat(41)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void attachesCustomTagAppliesUpvoteAndRejectsBlockedTags() {
        AttachCommunityTagUseCase attachUseCase =
                new AttachCommunityTagUseCase(mediaRepo, tagRepo, tx, FIXED_CLOCK);
        VoteCommunityTagUseCase voteUseCase =
                new VoteCommunityTagUseCase(mediaRepo, tagRepo, tx, FIXED_CLOCK);

        AttachCommunityTagUseCase.Result attached =
                attachUseCase.execute(user.id(), media.id(), null, "  Slow Burn ");
        assertThat(attached.tag().slug()).isEqualTo("slow-burn");
        assertThat(attached.tag().label()).isEqualTo("Slow Burn");
        assertThat(attached.tag().voteScore()).isEqualTo(1);
        assertThat(attached.tag().userVote()).isEqualTo((short) 1);

        VoteCommunityTagUseCase.Result cleared =
                voteUseCase.execute(user.id(), media.id(), "slow-burn", (short) 0);
        assertThat(cleared.removed()).isTrue();
        assertThat(cleared.tags()).isEmpty();

        tagRepo.tagsBySlug.put(
                TagSlug.of("spam-tag"),
                new Tag(new TagId(UUID.randomUUID()), TagSlug.of("spam-tag"), "Spam Tag", TagOrigin.USER, null, false, true)
        );
        assertThatThrownBy(() -> attachUseCase.execute(user.id(), media.id(), "spam-tag", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed");
        assertThatThrownBy(() -> voteUseCase.execute(user.id(), media.id(), "spam-tag", (short) 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void enforcesPerTitleAndPerUserCapsAndMissingMediaGuard() {
        AttachCommunityTagUseCase attachUseCase =
                new AttachCommunityTagUseCase(mediaRepo, tagRepo, tx, FIXED_CLOCK);

        assertThatThrownBy(() -> attachUseCase.execute(user.id(), MediaId.random(), null, "Cozy Vibe"))
                .isInstanceOf(ResourceNotFoundException.class);

        tagRepo.userAttachedCount = AttachCommunityTagUseCase.MAX_USER_TAGS_PER_TITLE;
        assertThatThrownBy(() -> attachUseCase.execute(user.id(), media.id(), null, "One Too Many"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maximum");

        tagRepo.userAttachedCount = 0;
        tagRepo.userCreatedCount = AttachCommunityTagUseCase.MAX_CREATED_TAGS_PER_USER;
        assertThatThrownBy(() -> attachUseCase.execute(user.id(), media.id(), null, "Too Many Custom"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maximum");
    }

    @Test
    void adminTagModerationEnforcesAdminRoleAndMergeValidation() {
        ListCommunityTagsAdminUseCase listUseCase = new ListCommunityTagsAdminUseCase(userRepo, tagRepo);
        UnlinkTitleTagAdminUseCase unlinkUseCase = new UnlinkTitleTagAdminUseCase(userRepo, tagRepo, tx);
        SetTagBlockedAdminUseCase blockUseCase = new SetTagBlockedAdminUseCase(userRepo, tagRepo, tx);
        DeleteCommunityTagAdminUseCase deleteUseCase = new DeleteCommunityTagAdminUseCase(userRepo, tagRepo, tx);
        MergeCommunityTagsAdminUseCase mergeUseCase = new MergeCommunityTagsAdminUseCase(userRepo, tagRepo, tx);

        assertThatThrownBy(() -> listUseCase.execute(user.id(), "USER", "ALL", "", 20, 0))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> blockUseCase.execute(user.id(), "slow-burn", true))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> deleteUseCase.execute(user.id(), "slow-burn"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> unlinkUseCase.execute(user.id(), media.id(), "slow-burn"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> mergeUseCase.execute(user.id(), "a", "b"))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> mergeUseCase.execute(admin.id(), "same-slug", "same-slug"))
                .isInstanceOf(IllegalArgumentException.class);

        Tag created = Tag.userCreated("Slow Burn");
        tagRepo.tagsBySlug.put(created.slug(), created);
        Tag blocked = blockUseCase.execute(admin.id(), "slow-burn", true);
        assertThat(blocked.blocked()).isTrue();
    }

    private static final class StubCommunityTagRepository implements CommunityTagRepository {
        final Map<TagSlug, Tag> tagsBySlug = new LinkedHashMap<>();
        final Map<TagSlug, Integer> scoresBySlug = new LinkedHashMap<>();
        final Map<TagSlug, Short> votesBySlug = new LinkedHashMap<>();
        int userAttachedCount;
        int userCreatedCount;

        @Override
        public Optional<Tag> findBySlug(TagSlug slug) {
            return Optional.ofNullable(tagsBySlug.get(slug));
        }

        @Override
        public List<CommunityTag> findVisibleByMediaId(MediaId mediaId) {
            List<CommunityTag> result = new ArrayList<>();
            for (Map.Entry<TagSlug, Integer> entry : scoresBySlug.entrySet()) {
                Tag tag = tagsBySlug.get(entry.getKey());
                if (tag != null && !tag.blocked() && entry.getValue() >= 0) {
                    result.add(new CommunityTag(tag, entry.getValue(), TagOrigin.USER));
                }
            }
            return result;
        }

        @Override
        public Map<TagSlug, Short> findUserVotesForMedia(UserId userId, MediaId mediaId) {
            return Map.copyOf(votesBySlug);
        }

        @Override
        public List<CommunityTag> findUserDownvotedHiddenByMediaId(UserId userId, MediaId mediaId) {
            return List.of();
        }

        @Override
        public List<TagSearchOption> searchCommunityTags(String query, int limit) {
            return List.of();
        }

        @Override
        public int countUserAttachedTags(MediaId mediaId) {
            return userAttachedCount;
        }

        @Override
        public int countTagsCreatedByUser(UserId userId) {
            return userCreatedCount;
        }

        @Override
        public CommunityTag attachAndUpvote(UserId actorId, MediaId mediaId, TagSlug slug, String label, Instant now) {
            Tag tag = tagsBySlug.computeIfAbsent(slug, s -> Tag.userCreated(s, label));
            int nextScore = scoresBySlug.getOrDefault(slug, 0) + 1;
            scoresBySlug.put(slug, nextScore);
            votesBySlug.put(slug, (short) 1);
            return new CommunityTag(tag, nextScore, TagOrigin.USER);
        }

        @Override
        public VoteMutationResult castOrClearVote(UserId actorId, MediaId mediaId, TagSlug slug, short vote, Instant now) {
            short prev = votesBySlug.getOrDefault(slug, (short) 0);
            int next = scoresBySlug.getOrDefault(slug, 0) + (vote - prev);
            if (vote == 0) {
                votesBySlug.remove(slug);
            } else {
                votesBySlug.put(slug, vote);
            }
            if (next <= 0 && votesBySlug.get(slug) == null) {
                scoresBySlug.remove(slug);
                return new VoteMutationResult(slug, 0, (short) 0, true, false);
            }
            scoresBySlug.put(slug, next);
            return new VoteMutationResult(slug, next, vote, false, next < 0);
        }

        @Override
        public void deleteAllVotesByUserAndAdjustScores(UserId userId) {
            votesBySlug.clear();
        }

        @Override
        public AdminModerationPage listModerationQueue(
                TagOrigin optionalOrigin,
                ModerationStatusFilter statusFilter,
                String query,
                int limit,
                int offset
        ) {
            return new AdminModerationPage(List.of(), 0, List.of(), 0);
        }

        @Override
        public boolean unlinkTagFromTitle(MediaId mediaId, TagSlug slug) {
            return scoresBySlug.remove(slug) != null;
        }

        @Override
        public Tag setTagBlocked(TagSlug slug, boolean blocked) {
            Tag existing = tagsBySlug.get(slug);
            if (existing == null) {
                throw new ResourceNotFoundException("Tag not found");
            }
            Tag updated = new Tag(
                    existing.id(),
                    existing.slug(),
                    existing.label(),
                    existing.origin(),
                    existing.tmdbKeywordId(),
                    !blocked && existing.curated(),
                    blocked
            );
            tagsBySlug.put(slug, updated);
            return updated;
        }

        @Override
        public void deleteTagGlobally(TagSlug slug) {
            tagsBySlug.remove(slug);
            scoresBySlug.remove(slug);
        }

        @Override
        public MergeTagsResult mergeTags(TagSlug sourceSlug, TagSlug targetSlug) {
            return new MergeTagsResult(sourceSlug, targetSlug, 0, 0, 0);
        }
    }
}
