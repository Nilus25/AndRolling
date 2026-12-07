-- [jooq ignore start]
CREATE INDEX IF NOT EXISTS idx_media_items_overview_fts
    ON media_items USING GIN (to_tsvector('english', coalesce(overview, '')));
-- [jooq ignore stop]
