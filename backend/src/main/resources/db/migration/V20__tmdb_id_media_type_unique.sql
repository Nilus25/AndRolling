ALTER TABLE media_items
    DROP CONSTRAINT IF EXISTS uq_media_items_tmdb_id;

ALTER TABLE media_items
    ADD CONSTRAINT uq_media_items_tmdb_id_media_type UNIQUE (tmdb_id, media_type_id);
