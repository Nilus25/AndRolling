-- [jooq ignore start]
CREATE INDEX IF NOT EXISTS idx_media_collections_name_trgm
    ON media_collections USING GIN (name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_media_items_browse_popularity
    ON media_items ((COALESCE(tmdb_popularity, 0)) DESC, (COALESCE(imdb_votes, 0)) DESC, id ASC);
-- [jooq ignore stop]

DROP INDEX IF EXISTS idx_media_items_popularity;
