ALTER TABLE watchlists
    ADD COLUMN live_operator VARCHAR(16);

ALTER TABLE watchlists
    ADD CONSTRAINT chk_watchlists_live_operator
        CHECK (live_operator IS NULL OR live_operator IN ('UNION', 'INTERSECTION', 'DIFFERENCE'));

CREATE TABLE watchlist_live_sources (
    watchlist_id UUID NOT NULL REFERENCES watchlists(id) ON DELETE RESTRICT,
    position SMALLINT NOT NULL CHECK (position >= 0 AND position < 5),
    source_kind VARCHAR(16) NOT NULL CHECK (source_kind IN ('PERSISTED', 'VIRTUAL')),
    source_watchlist_id UUID REFERENCES watchlists(id) ON DELETE RESTRICT,
    source_virtual_kind VARCHAR(32) CHECK (source_virtual_kind IN ('SEEN', 'IN_PROGRESS', 'REVIEWED')),
    PRIMARY KEY (watchlist_id, position),
    CONSTRAINT chk_live_sources_shape CHECK (
        (source_kind = 'VIRTUAL' AND source_virtual_kind IS NOT NULL AND source_watchlist_id IS NULL)
        OR (source_kind = 'PERSISTED' AND source_virtual_kind IS NULL)
    ),
    CONSTRAINT chk_live_sources_no_self CHECK (
        source_watchlist_id IS NULL OR source_watchlist_id <> watchlist_id
    )
);

CREATE INDEX idx_watchlist_live_sources_source_watchlist
    ON watchlist_live_sources (source_watchlist_id);
