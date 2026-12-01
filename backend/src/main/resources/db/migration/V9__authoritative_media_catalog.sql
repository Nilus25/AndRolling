CREATE TABLE media_types (
    id    UUID PRIMARY KEY,
    code  VARCHAR(32) NOT NULL UNIQUE,
    label VARCHAR(64) NOT NULL UNIQUE
);

INSERT INTO media_types (id, code, label) VALUES
    ('11111111-1111-4111-8111-111111111101', 'MOVIE', 'Movie'),
    ('11111111-1111-4111-8111-111111111102', 'TV_SERIES', 'TV Series'),
    ('11111111-1111-4111-8111-111111111103', 'TV_MOVIE', 'TV Movie'),
    ('11111111-1111-4111-8111-111111111104', 'SHORT', 'Short'),
    ('11111111-1111-4111-8111-111111111105', 'TV_MINI_SERIES', 'TV Mini Series');

CREATE TABLE genres (
    id    UUID PRIMARY KEY,
    code  VARCHAR(32) NOT NULL UNIQUE,
    label VARCHAR(64) NOT NULL UNIQUE
);

INSERT INTO genres (id, code, label) VALUES
    ('22222222-2222-4222-8222-222222222201', 'ACTION', 'Action'),
    ('22222222-2222-4222-8222-222222222202', 'ADVENTURE', 'Adventure'),
    ('22222222-2222-4222-8222-222222222203', 'ANIMATION', 'Animation'),
    ('22222222-2222-4222-8222-222222222204', 'BIOGRAPHY', 'Biography'),
    ('22222222-2222-4222-8222-222222222205', 'COMEDY', 'Comedy'),
    ('22222222-2222-4222-8222-222222222206', 'CRIME', 'Crime'),
    ('22222222-2222-4222-8222-222222222207', 'DOCUMENTARY', 'Documentary'),
    ('22222222-2222-4222-8222-222222222208', 'DRAMA', 'Drama'),
    ('22222222-2222-4222-8222-222222222209', 'FAMILY', 'Family'),
    ('22222222-2222-4222-8222-222222222210', 'FANTASY', 'Fantasy'),
    ('22222222-2222-4222-8222-222222222211', 'FILM_NOIR', 'Film-Noir'),
    ('22222222-2222-4222-8222-222222222212', 'GAME_SHOW', 'Game-Show'),
    ('22222222-2222-4222-8222-222222222213', 'HISTORY', 'History'),
    ('22222222-2222-4222-8222-222222222214', 'HORROR', 'Horror'),
    ('22222222-2222-4222-8222-222222222215', 'MUSIC', 'Music'),
    ('22222222-2222-4222-8222-222222222216', 'MUSICAL', 'Musical'),
    ('22222222-2222-4222-8222-222222222217', 'MYSTERY', 'Mystery'),
    ('22222222-2222-4222-8222-222222222218', 'NEWS', 'News'),
    ('22222222-2222-4222-8222-222222222219', 'REALITY_TV', 'Reality-TV'),
    ('22222222-2222-4222-8222-222222222220', 'ROMANCE', 'Romance'),
    ('22222222-2222-4222-8222-222222222221', 'SCI_FI', 'Sci-Fi'),
    ('22222222-2222-4222-8222-222222222222', 'SHORT', 'Short'),
    ('22222222-2222-4222-8222-222222222223', 'SPORT', 'Sport'),
    ('22222222-2222-4222-8222-222222222224', 'TALK_SHOW', 'Talk-Show'),
    ('22222222-2222-4222-8222-222222222225', 'THRILLER', 'Thriller'),
    ('22222222-2222-4222-8222-222222222226', 'WAR', 'War'),
    ('22222222-2222-4222-8222-222222222227', 'WESTERN', 'Western');

UPDATE users
SET last_generated_imdb_id = NULL
WHERE last_generated_imdb_id IN (
    SELECT mi.imdb_id
    FROM media_items mi
    WHERE NOT EXISTS (
        SELECT 1
        FROM media_types mt
        WHERE LOWER(mt.label) = LOWER(TRIM(mi.media_type))
           OR LOWER(mt.code) = LOWER(TRIM(mi.media_type))
    )
);

DELETE FROM watchlist_items
WHERE imdb_id IN (
    SELECT mi.imdb_id
    FROM media_items mi
    WHERE NOT EXISTS (
        SELECT 1
        FROM media_types mt
        WHERE LOWER(mt.label) = LOWER(TRIM(mi.media_type))
           OR LOWER(mt.code) = LOWER(TRIM(mi.media_type))
    )
);

DELETE FROM user_seen_media
WHERE imdb_id IN (
    SELECT mi.imdb_id
    FROM media_items mi
    WHERE NOT EXISTS (
        SELECT 1
        FROM media_types mt
        WHERE LOWER(mt.label) = LOWER(TRIM(mi.media_type))
           OR LOWER(mt.code) = LOWER(TRIM(mi.media_type))
    )
);

DELETE FROM media_item_genres
WHERE imdb_id IN (
    SELECT mi.imdb_id
    FROM media_items mi
    WHERE NOT EXISTS (
        SELECT 1
        FROM media_types mt
        WHERE LOWER(mt.label) = LOWER(TRIM(mi.media_type))
           OR LOWER(mt.code) = LOWER(TRIM(mi.media_type))
    )
);

DELETE FROM media_items
WHERE NOT EXISTS (
    SELECT 1
    FROM media_types mt
    WHERE LOWER(mt.label) = LOWER(TRIM(media_items.media_type))
       OR LOWER(mt.code) = LOWER(TRIM(media_items.media_type))
);

DELETE FROM media_item_genres
WHERE NOT EXISTS (
    SELECT 1
    FROM genres g
    WHERE LOWER(g.label) = LOWER(TRIM(media_item_genres.genre))
       OR LOWER(g.code) = LOWER(TRIM(media_item_genres.genre))
);

ALTER TABLE media_items
    ADD COLUMN id UUID DEFAULT gen_random_uuid(),
    ADD COLUMN tmdb_id BIGINT,
    ADD COLUMN media_type_id UUID,
    ADD COLUMN imdb_rating NUMERIC(3, 1),
    ADD COLUMN imdb_votes INT,
    ADD COLUMN tmdb_rating NUMERIC(3, 1),
    ADD COLUMN tmdb_votes INT,
    ADD COLUMN rt_critic_score SMALLINT,
    ADD COLUMN metacritic_score SMALLINT,
    ADD COLUMN poster_path VARCHAR(128),
    ADD COLUMN original_language VARCHAR(16),
    ADD COLUMN origin_country VARCHAR(128),
    ADD COLUMN rated VARCHAR(32),
    ADD COLUMN overview TEXT,
    ADD COLUMN omdb_enriched_at TIMESTAMPTZ,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

/* [jooq ignore start] */
UPDATE media_items
SET id = gen_random_uuid()
WHERE id IS NULL;
/* [jooq ignore stop] */

UPDATE media_items
SET media_type_id = (
        SELECT mt.id
        FROM media_types mt
        WHERE LOWER(mt.label) = LOWER(TRIM(media_items.media_type))
           OR LOWER(mt.code) = LOWER(TRIM(media_items.media_type))
        LIMIT 1
    ),
    imdb_rating = rating,
    imdb_votes = num_votes,
    source = CASE WHEN source = 'API' THEN 'COMPOSITE' ELSE source END;

ALTER TABLE media_item_genres
    ADD COLUMN media_id UUID,
    ADD COLUMN genre_id UUID;

UPDATE media_item_genres
SET media_id = (
        SELECT mi.id
        FROM media_items mi
        WHERE mi.imdb_id = media_item_genres.imdb_id
    ),
    genre_id = (
        SELECT g.id
        FROM genres g
        WHERE LOWER(g.label) = LOWER(TRIM(media_item_genres.genre))
           OR LOWER(g.code) = LOWER(TRIM(media_item_genres.genre))
        LIMIT 1
    );

ALTER TABLE watchlist_items
    ADD COLUMN media_id UUID;

UPDATE watchlist_items
SET media_id = (
    SELECT mi.id
    FROM media_items mi
    WHERE mi.imdb_id = watchlist_items.imdb_id
);

ALTER TABLE user_seen_media
    ADD COLUMN media_id UUID;

UPDATE user_seen_media
SET media_id = (
    SELECT mi.id
    FROM media_items mi
    WHERE mi.imdb_id = user_seen_media.imdb_id
);

ALTER TABLE users
    ADD COLUMN last_generated_media_id UUID;

UPDATE users
SET last_generated_media_id = (
    SELECT mi.id
    FROM media_items mi
    WHERE mi.imdb_id = users.last_generated_imdb_id
)
WHERE last_generated_imdb_id IS NOT NULL;

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_last_generated_imdb_id_fkey;
ALTER TABLE users DROP CONSTRAINT IF EXISTS "CONSTRAINT_6A6";
ALTER TABLE users DROP COLUMN last_generated_imdb_id;

ALTER TABLE media_item_genres DROP CONSTRAINT IF EXISTS media_item_genres_imdb_id_fkey;
ALTER TABLE media_item_genres DROP CONSTRAINT IF EXISTS "CONSTRAINT_2";
ALTER TABLE media_item_genres DROP CONSTRAINT IF EXISTS media_item_genres_pkey;
ALTER TABLE media_item_genres DROP CONSTRAINT IF EXISTS "CONSTRAINT_23";
DROP INDEX IF EXISTS idx_media_item_genres_genre;
ALTER TABLE media_item_genres DROP COLUMN imdb_id;
ALTER TABLE media_item_genres DROP COLUMN genre;
ALTER TABLE media_item_genres ALTER COLUMN media_id SET NOT NULL;
ALTER TABLE media_item_genres ALTER COLUMN genre_id SET NOT NULL;

ALTER TABLE watchlist_items DROP CONSTRAINT IF EXISTS watchlist_items_imdb_id_fkey;
ALTER TABLE watchlist_items DROP CONSTRAINT IF EXISTS "CONSTRAINT_DA";
ALTER TABLE watchlist_items DROP CONSTRAINT IF EXISTS watchlist_items_pkey;
ALTER TABLE watchlist_items DROP CONSTRAINT IF EXISTS "CONSTRAINT_DA3";
DROP INDEX IF EXISTS idx_watchlist_items_imdb_id;
ALTER TABLE watchlist_items DROP COLUMN imdb_id;
ALTER TABLE watchlist_items ALTER COLUMN media_id SET NOT NULL;

ALTER TABLE user_seen_media DROP CONSTRAINT IF EXISTS user_seen_media_imdb_id_fkey;
ALTER TABLE user_seen_media DROP CONSTRAINT IF EXISTS "CONSTRAINT_EA";
ALTER TABLE user_seen_media DROP CONSTRAINT IF EXISTS user_seen_media_pkey;
ALTER TABLE user_seen_media DROP CONSTRAINT IF EXISTS "CONSTRAINT_EAA";
DROP INDEX IF EXISTS idx_user_seen_media_imdb_id;
ALTER TABLE user_seen_media DROP COLUMN imdb_id;
ALTER TABLE user_seen_media ALTER COLUMN media_id SET NOT NULL;

ALTER TABLE media_items DROP CONSTRAINT IF EXISTS media_items_pkey;
ALTER TABLE media_items DROP CONSTRAINT IF EXISTS "CONSTRAINT_F";
ALTER TABLE media_items ALTER COLUMN id SET NOT NULL;
ALTER TABLE media_items ALTER COLUMN media_type_id SET NOT NULL;
ALTER TABLE media_items ALTER COLUMN imdb_id DROP NOT NULL;
ALTER TABLE media_items ALTER COLUMN imdb_url DROP NOT NULL;
ALTER TABLE media_items DROP COLUMN media_type;
ALTER TABLE media_items DROP COLUMN rating;
ALTER TABLE media_items DROP COLUMN num_votes;

ALTER TABLE media_items
    ADD CONSTRAINT media_items_pkey PRIMARY KEY (id),
    ADD CONSTRAINT uq_media_items_imdb_id UNIQUE (imdb_id),
    ADD CONSTRAINT uq_media_items_tmdb_id UNIQUE (tmdb_id),
    ADD CONSTRAINT fk_media_items_media_type FOREIGN KEY (media_type_id) REFERENCES media_types(id) ON DELETE RESTRICT,
    ADD CONSTRAINT chk_media_items_imdb_rating CHECK (imdb_rating IS NULL OR (imdb_rating >= 0.0 AND imdb_rating <= 10.0)),
    ADD CONSTRAINT chk_media_items_imdb_votes CHECK (imdb_votes IS NULL OR imdb_votes >= 0),
    ADD CONSTRAINT chk_media_items_tmdb_rating CHECK (tmdb_rating IS NULL OR (tmdb_rating >= 0.0 AND tmdb_rating <= 10.0)),
    ADD CONSTRAINT chk_media_items_tmdb_votes CHECK (tmdb_votes IS NULL OR tmdb_votes >= 0),
    ADD CONSTRAINT chk_media_items_rt_critic_score CHECK (rt_critic_score IS NULL OR (rt_critic_score >= 0 AND rt_critic_score <= 100)),
    ADD CONSTRAINT chk_media_items_metacritic_score CHECK (metacritic_score IS NULL OR (metacritic_score >= 0 AND metacritic_score <= 100));

ALTER TABLE media_item_genres
    ADD CONSTRAINT media_item_genres_pkey PRIMARY KEY (media_id, genre_id),
    ADD CONSTRAINT fk_media_item_genres_media FOREIGN KEY (media_id) REFERENCES media_items(id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_media_item_genres_genre FOREIGN KEY (genre_id) REFERENCES genres(id) ON DELETE RESTRICT;

CREATE INDEX idx_media_item_genres_genre_id ON media_item_genres(genre_id);

ALTER TABLE watchlist_items
    ADD CONSTRAINT watchlist_items_pkey PRIMARY KEY (watchlist_id, media_id),
    ADD CONSTRAINT fk_watchlist_items_media FOREIGN KEY (media_id) REFERENCES media_items(id) ON DELETE CASCADE;

CREATE INDEX idx_watchlist_items_media_id ON watchlist_items(media_id);

ALTER TABLE user_seen_media
    ADD CONSTRAINT user_seen_media_pkey PRIMARY KEY (user_id, media_id),
    ADD CONSTRAINT fk_user_seen_media_media FOREIGN KEY (media_id) REFERENCES media_items(id) ON DELETE CASCADE;

CREATE INDEX idx_user_seen_media_media_id ON user_seen_media(media_id);

ALTER TABLE users
    ADD CONSTRAINT fk_users_last_generated_media FOREIGN KEY (last_generated_media_id) REFERENCES media_items(id) ON DELETE SET NULL;

CREATE TABLE catalog_sync_state (
    feed_name   VARCHAR(64) PRIMARY KEY,
    next_page   INT NOT NULL DEFAULT 1 CHECK (next_page >= 1),
    last_run_at TIMESTAMPTZ
);
