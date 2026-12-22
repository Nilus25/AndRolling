ALTER TABLE tags
    ADD COLUMN blocked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE tags
    ADD COLUMN created_by_user_id UUID REFERENCES users(id) ON DELETE RESTRICT;

CREATE INDEX idx_tags_source_blocked_label
    ON tags (source, blocked, label);

CREATE INDEX idx_tags_created_by_user
    ON tags (created_by_user_id);

ALTER TABLE title_tags
    ADD COLUMN added_by VARCHAR(16) NOT NULL DEFAULT 'SYSTEM';

ALTER TABLE title_tags
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE title_tags
    ADD CONSTRAINT chk_title_tags_added_by CHECK (added_by IN ('SYSTEM', 'USER'));

CREATE INDEX idx_title_tags_media_score
    ON title_tags (media_id, vote_score DESC, tag_id);

CREATE INDEX idx_title_tags_score_created
    ON title_tags (vote_score ASC, created_at DESC);

ALTER TABLE tag_votes DROP CONSTRAINT IF EXISTS tag_votes_user_id_fkey;
ALTER TABLE tag_votes
    ADD CONSTRAINT tag_votes_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT;

CREATE INDEX idx_tag_votes_user_id
    ON tag_votes (user_id);
