ALTER TABLE users
    ADD COLUMN IF NOT EXISTS watch_region VARCHAR(2);

CREATE TABLE IF NOT EXISTS user_streaming_subscriptions (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    tmdb_provider_id INT NOT NULL REFERENCES watch_providers(tmdb_provider_id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, tmdb_provider_id)
);

CREATE INDEX IF NOT EXISTS idx_user_streaming_subscriptions_user
    ON user_streaming_subscriptions(user_id);

CREATE INDEX IF NOT EXISTS idx_media_watch_providers_region_provider
    ON media_watch_providers(region_code, tmdb_provider_id, media_id);
