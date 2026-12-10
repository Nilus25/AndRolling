-- [jooq ignore start]
CREATE INDEX IF NOT EXISTS idx_media_items_lower_title_year
    ON media_items (LOWER(title), release_year);

CREATE INDEX IF NOT EXISTS idx_media_items_lower_orig_title_year
    ON media_items (LOWER(original_title), release_year)
    WHERE original_title IS NOT NULL;
-- [jooq ignore stop]

ALTER TABLE user_reviews
    DROP CONSTRAINT IF EXISTS user_reviews_review_text_check;

ALTER TABLE user_reviews
    ADD CONSTRAINT chk_user_reviews_review_text_length
    CHECK (review_text IS NULL OR char_length(review_text) <= 10000);
