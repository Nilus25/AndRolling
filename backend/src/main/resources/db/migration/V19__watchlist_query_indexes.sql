-- [jooq ignore start]
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_media_items_title_trgm
    ON media_items USING GIN (title gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_media_items_original_title_trgm
    ON media_items USING GIN (original_title gin_trgm_ops)
    WHERE original_title IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_media_items_director_trgm
    ON media_items USING GIN (director gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_people_name_trgm
    ON people USING GIN (name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_studios_name_trgm
    ON studios USING GIN (name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_tags_label_trgm
    ON tags USING GIN (label gin_trgm_ops);
-- [jooq ignore stop]

CREATE INDEX IF NOT EXISTS idx_media_watch_providers_media_region_provider
    ON media_watch_providers (media_id, region_code, tmdb_provider_id);
