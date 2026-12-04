ALTER TABLE watchlists
    ADD COLUMN deleted_at TIMESTAMPTZ NULL;

DROP INDEX IF EXISTS idx_watchlists_owner_name;

-- [jooq ignore start]
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE UNIQUE INDEX uq_watchlists_owner_name_active
    ON watchlists(owner_user_id, LOWER(name))
    WHERE deleted_at IS NULL;

CREATE INDEX idx_watchlists_deleted_purge
    ON watchlists(deleted_at)
    WHERE deleted_at IS NOT NULL;

CREATE INDEX idx_watchlists_public_active
    ON watchlists(created_at DESC)
    WHERE visibility = 'PUBLIC' AND deleted_at IS NULL;

CREATE INDEX idx_watchlists_name_trgm
    ON watchlists USING gin (name gin_trgm_ops)
    WHERE visibility = 'PUBLIC' AND deleted_at IS NULL;

CREATE INDEX idx_tags_label_trgm
    ON tags USING gin (label gin_trgm_ops);
-- [jooq ignore stop]

CREATE TABLE watchlist_pins (
    user_id      UUID        NOT NULL REFERENCES users(id)      ON DELETE RESTRICT,
    watchlist_id UUID        NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    pinned_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, watchlist_id)
);

CREATE INDEX idx_watchlist_pins_watchlist ON watchlist_pins(watchlist_id);

CREATE TABLE watchlist_tags (
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    tag_id       UUID NOT NULL REFERENCES tags(id)       ON DELETE RESTRICT,
    PRIMARY KEY (watchlist_id, tag_id)
);

CREATE INDEX idx_watchlist_tags_tag ON watchlist_tags(tag_id, watchlist_id);
