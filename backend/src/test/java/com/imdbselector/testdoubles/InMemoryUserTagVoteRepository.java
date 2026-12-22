package com.imdbselector.testdoubles;

import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class InMemoryUserTagVoteRepository implements UserTagVoteRepository {
    private final Map<UserId, Map<String, UserTagVote>> store = new LinkedHashMap<>();

    @Override
    public List<UserTagVote> findByUser(UserId userId) {
        Map<String, UserTagVote> userVotes = store.get(userId);
        if (userVotes == null) {
            return List.of();
        }
        return List.copyOf(userVotes.values());
    }

    @Override
    public void upsertVote(UserId userId, MediaId mediaId, TagSlug tagSlug, short vote) {
        upsertVote(userId, mediaId, tagSlug, null, vote);
    }

    @Override
    public void upsertVote(UserId userId, MediaId mediaId, TagSlug tagSlug, String optionalLabel, short vote) {
        store.computeIfAbsent(userId, ignored -> new LinkedHashMap<>())
                .put(mediaId.value() + ":" + tagSlug.value(), new UserTagVote(mediaId, tagSlug, optionalLabel, vote));
    }
}
