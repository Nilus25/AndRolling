ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_watchlists_visibility ON watchlists (visibility);
CREATE INDEX IF NOT EXISTS idx_media_item_genres_genre ON media_item_genres (genre);

ALTER TABLE watchlists
    ADD CONSTRAINT chk_watchlists_visibility CHECK (visibility IN ('PRIVATE', 'SHARED', 'PUBLIC'));

ALTER TABLE users
    ADD CONSTRAINT chk_users_query_flavor CHECK (query_flavor IN ('NETFLIX_AND_CHILL', 'MOVIE_GEEK', 'CINEPHILE', 'VO_ENTHUSIAST'));
