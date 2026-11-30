ALTER TABLE watchlists
    ADD COLUMN is_official BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_watchlists_official ON watchlists (is_official);
