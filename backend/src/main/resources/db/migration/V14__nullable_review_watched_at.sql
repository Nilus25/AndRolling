ALTER TABLE user_reviews
    ALTER COLUMN watched_at DROP NOT NULL;

ALTER TABLE user_reviews
    ALTER COLUMN watched_at SET DEFAULT NULL;
