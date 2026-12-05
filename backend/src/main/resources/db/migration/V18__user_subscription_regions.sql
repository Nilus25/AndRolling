CREATE TABLE user_streaming_subscriptions_new (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    tmdb_provider_id INT NOT NULL REFERENCES watch_providers(tmdb_provider_id) ON DELETE RESTRICT,
    region_code VARCHAR(2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, tmdb_provider_id, region_code)
);

INSERT INTO user_streaming_subscriptions_new (user_id, tmdb_provider_id, region_code, created_at)
SELECT
    uss.user_id,
    uss.tmdb_provider_id,
    COALESCE(
        (SELECT UPPER(TRIM(u.watch_region)) FROM users u WHERE u.id = uss.user_id AND u.watch_region IS NOT NULL AND TRIM(u.watch_region) <> ''),
        'ES'
    ),
    uss.created_at
FROM user_streaming_subscriptions uss;

DROP TABLE user_streaming_subscriptions;

ALTER TABLE user_streaming_subscriptions_new RENAME TO user_streaming_subscriptions;

CREATE INDEX IF NOT EXISTS idx_user_streaming_subscriptions_user
    ON user_streaming_subscriptions(user_id);

CREATE INDEX IF NOT EXISTS idx_user_streaming_subscriptions_user_region
    ON user_streaming_subscriptions(user_id, region_code);
