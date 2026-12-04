ALTER TABLE media_items
    ADD COLUMN app_rating_sum NUMERIC(12, 1) NOT NULL DEFAULT 0.0;

ALTER TABLE media_items
    ADD COLUMN app_rating_count INT NOT NULL DEFAULT 0;

ALTER TABLE media_items
    ADD CONSTRAINT chk_media_items_app_rating_sum CHECK (app_rating_sum >= 0.0);

ALTER TABLE media_items
    ADD CONSTRAINT chk_media_items_app_rating_count CHECK (app_rating_count >= 0);

CREATE TABLE user_media_ratings (
    user_id    UUID          NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    media_id   UUID          NOT NULL REFERENCES media_items(id) ON DELETE RESTRICT,
    rating     NUMERIC(3, 1) NOT NULL CHECK (rating >= 0.0 AND rating <= 10.0),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, media_id)
);

CREATE INDEX idx_user_media_ratings_media_id ON user_media_ratings(media_id);
CREATE INDEX idx_user_media_ratings_user_rating ON user_media_ratings(user_id, rating DESC);

CREATE TABLE user_reviews (
    id          UUID          PRIMARY KEY,
    user_id     UUID          NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    media_id    UUID          NOT NULL REFERENCES media_items(id) ON DELETE RESTRICT,
    rating      NUMERIC(3, 1) NULL CHECK (rating IS NULL OR (rating >= 0.0 AND rating <= 10.0)),
    review_text TEXT          NULL CHECK (review_text IS NULL OR char_length(review_text) <= 1000),
    watched_at  DATE          NOT NULL DEFAULT CURRENT_DATE,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_user_reviews_user_media_date ON user_reviews(user_id, media_id, watched_at DESC, created_at DESC);
CREATE INDEX idx_user_reviews_user_watched ON user_reviews(user_id, watched_at DESC);
