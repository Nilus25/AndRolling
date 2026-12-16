ALTER TABLE watchlists
    ADD COLUMN rooms_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE watchlist_suggestions (
    id UUID PRIMARY KEY,
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    media_id UUID NOT NULL REFERENCES media_items(id) ON DELETE RESTRICT,
    author_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    note VARCHAR(300),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    vote_count INT NOT NULL DEFAULT 0,
    resolved_by_user_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_watchlist_suggestions_status CHECK (status IN ('PENDING', 'ACCEPTED', 'DISMISSED')),
    CONSTRAINT chk_watchlist_suggestions_vote_count CHECK (vote_count >= 0)
);

CREATE INDEX idx_watchlist_suggestions_list_status_votes
    ON watchlist_suggestions (watchlist_id, status, vote_count DESC, created_at DESC);
CREATE INDEX idx_watchlist_suggestions_author
    ON watchlist_suggestions (author_user_id, created_at DESC);
CREATE INDEX idx_watchlist_suggestions_created
    ON watchlist_suggestions (created_at DESC);

-- [jooq ignore start]
CREATE UNIQUE INDEX uq_watchlist_suggestions_pending
    ON watchlist_suggestions (watchlist_id, media_id)
    WHERE status = 'PENDING';
-- [jooq ignore stop]

CREATE TABLE watchlist_suggestion_votes (
    suggestion_id UUID NOT NULL REFERENCES watchlist_suggestions(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    voted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (suggestion_id, user_id)
);

CREATE INDEX idx_watchlist_suggestion_votes_user
    ON watchlist_suggestion_votes (user_id);

CREATE TABLE watchlist_comments (
    id UUID PRIMARY KEY,
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    author_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    body VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_watchlist_comments_list_created
    ON watchlist_comments (watchlist_id, created_at DESC);
CREATE INDEX idx_watchlist_comments_author
    ON watchlist_comments (author_user_id, created_at DESC);
CREATE INDEX idx_watchlist_comments_created
    ON watchlist_comments (created_at DESC);
