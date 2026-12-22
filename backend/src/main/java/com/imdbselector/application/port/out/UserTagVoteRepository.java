package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;

import java.util.List;

public interface UserTagVoteRepository {
    List<UserTagVote> findByUser(UserId userId);

    void upsertVote(UserId userId, MediaId mediaId, TagSlug tagSlug, short vote);

    default void upsertVote(UserId userId, MediaId mediaId, TagSlug tagSlug, String optionalLabel, short vote) {
        upsertVote(userId, mediaId, tagSlug, vote);
    }
}
