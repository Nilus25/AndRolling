ALTER TABLE watchlists DROP CONSTRAINT chk_watchlists_visibility;
UPDATE watchlists SET visibility = 'FRIENDS', share_code = NULL WHERE visibility = 'SHARED';
ALTER TABLE watchlists
    ADD CONSTRAINT chk_watchlists_visibility CHECK (visibility IN ('PRIVATE', 'FRIENDS', 'PUBLIC'));

ALTER TABLE users ADD COLUMN friend_code VARCHAR(16);

UPDATE users
SET friend_code =
    TRANSLATE(UPPER(SUBSTRING(REPLACE(CAST(id AS VARCHAR(36)), '-', ''), 1, 4)), '01', 'WX')
    || '-' ||
    TRANSLATE(UPPER(SUBSTRING(REPLACE(CAST(id AS VARCHAR(36)), '-', ''), 5, 4)), '01', 'YZ')
WHERE password_hash IS NOT NULL
  AND friend_code IS NULL;

CREATE UNIQUE INDEX idx_users_friend_code_unique ON users (friend_code);

CREATE TABLE friendships (
    user_low_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    user_high_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    requester_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    responded_at TIMESTAMPTZ,
    PRIMARY KEY (user_low_id, user_high_id),
    CONSTRAINT chk_friendships_order CHECK (user_low_id < user_high_id),
    CONSTRAINT chk_friendships_requester CHECK (requester_id = user_low_id OR requester_id = user_high_id),
    CONSTRAINT chk_friendships_status CHECK (status IN ('PENDING', 'ACCEPTED'))
);

CREATE INDEX idx_friendships_low_status ON friendships (user_low_id, status);
CREATE INDEX idx_friendships_high_status ON friendships (user_high_id, status);

CREATE TABLE watchlist_direct_shares (
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    recipient_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    shared_by_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    shared_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (watchlist_id, recipient_user_id),
    CONSTRAINT chk_direct_shares_distinct CHECK (recipient_user_id <> shared_by_user_id)
);

CREATE INDEX idx_watchlist_direct_shares_recipient ON watchlist_direct_shares (recipient_user_id);
CREATE INDEX idx_watchlist_direct_shares_owner_recipient ON watchlist_direct_shares (shared_by_user_id, recipient_user_id);
