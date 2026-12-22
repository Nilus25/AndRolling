ALTER TABLE watchlists
    ADD COLUMN like_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE watchlists
    ADD CONSTRAINT chk_watchlists_like_count_non_negative
        CHECK (like_count >= 0);

CREATE TABLE watchlist_likes (
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    liked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (watchlist_id, user_id)
);

CREATE INDEX idx_watchlist_likes_user
    ON watchlist_likes (user_id, liked_at DESC);

-- [jooq ignore start]
CREATE INDEX idx_watchlists_public_most_liked
    ON watchlists (is_official, like_count DESC, created_at DESC, id DESC)
    WHERE visibility = 'PUBLIC' AND deleted_at IS NULL;

CREATE INDEX idx_watchlists_public_newest
    ON watchlists (is_official, created_at DESC, id DESC)
    WHERE visibility = 'PUBLIC' AND deleted_at IS NULL;
-- [jooq ignore stop]
