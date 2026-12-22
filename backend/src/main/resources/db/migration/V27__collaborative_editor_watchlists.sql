ALTER TABLE watchlist_direct_shares
    ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'VIEWER';

ALTER TABLE watchlist_direct_shares
    ADD CONSTRAINT chk_watchlist_direct_shares_role CHECK (role IN ('VIEWER', 'EDITOR'));

CREATE INDEX idx_watchlist_direct_shares_recipient_role
    ON watchlist_direct_shares (recipient_user_id, role);
