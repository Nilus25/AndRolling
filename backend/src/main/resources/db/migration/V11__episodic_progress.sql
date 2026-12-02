ALTER TABLE user_seen_media
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'SEEN';

ALTER TABLE user_seen_media
    ADD CONSTRAINT chk_user_seen_media_status CHECK (status IN ('SEEN', 'IN_PROGRESS'));

CREATE INDEX idx_user_seen_media_user_status ON user_seen_media(user_id, status);
