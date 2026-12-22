package com.imdbselector.application.usecase.tag;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TitleTagSnapshotHelper {
    private TitleTagSnapshotHelper() {
    }

    public static List<TitleTagView> buildForTitle(
            CommunityTagRepository repository,
            MediaId mediaId,
            UserId actorId
    ) {
        List<CommunityTag> visible = repository.findVisibleByMediaId(mediaId);
        return buildFromVisible(repository, mediaId, actorId, visible);
    }

    public static List<TitleTagView> buildFromVisible(
            CommunityTagRepository repository,
            MediaId mediaId,
            UserId actorId,
            List<CommunityTag> visible
    ) {
        if (actorId == null || repository == null) {
            return visible.stream()
                    .map(ct -> new TitleTagView(
                            ct.tag().slug().value(),
                            ct.tag().label(),
                            ct.tag().origin(),
                            ct.voteScore(),
                            (short) 0,
                            false
                    ))
                    .toList();
        }
        Map<TagSlug, Short> userVotes = repository.findUserVotesForMedia(actorId, mediaId);
        List<TitleTagView> views = new ArrayList<>(visible.size());
        Set<TagSlug> included = new LinkedHashSet<>();
        for (CommunityTag ct : visible) {
            TagSlug slug = ct.tag().slug();
            included.add(slug);
            short vote = userVotes.getOrDefault(slug, (short) 0);
            views.add(new TitleTagView(
                    slug.value(),
                    ct.tag().label(),
                    ct.tag().origin(),
                    ct.voteScore(),
                    vote,
                    false
            ));
        }
        List<CommunityTag> hiddenOwn = repository.findUserDownvotedHiddenByMediaId(actorId, mediaId);
        for (CommunityTag ct : hiddenOwn) {
            TagSlug slug = ct.tag().slug();
            if (included.add(slug)) {
                short vote = userVotes.getOrDefault(slug, (short) -1);
                views.add(new TitleTagView(
                        slug.value(),
                        ct.tag().label(),
                        ct.tag().origin(),
                        ct.voteScore(),
                        vote,
                        true
                ));
            }
        }
        return List.copyOf(views);
    }
}
