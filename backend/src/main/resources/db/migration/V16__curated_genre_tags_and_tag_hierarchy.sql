ALTER TABLE tags
    ADD COLUMN curated BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_tags_curated ON tags (curated, label);

-- [jooq ignore start]
INSERT INTO tags (id, tmdb_keyword_id, slug, label, source, curated)
VALUES
    ('10000000-0000-0000-0000-000000000001', NULL, 'action', 'Action', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000002', NULL, 'adventure', 'Adventure', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000003', NULL, 'animation', 'Animation', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000004', NULL, 'biography', 'Biography', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000005', NULL, 'comedy', 'Comedy', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000006', NULL, 'crime', 'Crime', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000007', NULL, 'documentary', 'Documentary', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000008', NULL, 'drama', 'Drama', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000009', NULL, 'family', 'Family', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000010', NULL, 'fantasy', 'Fantasy', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000011', NULL, 'film-noir', 'Film-Noir', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000012', NULL, 'game-show', 'Game-Show', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000013', NULL, 'history', 'History', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000014', NULL, 'horror', 'Horror', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000015', NULL, 'music', 'Music', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000016', NULL, 'musical', 'Musical', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000017', NULL, 'mystery', 'Mystery', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000018', NULL, 'news', 'News', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000019', NULL, 'reality-tv', 'Reality-TV', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000020', NULL, 'romance', 'Romance', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000021', NULL, 'sci-fi', 'Sci-Fi', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000022', NULL, 'short', 'Short', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000023', NULL, 'sport', 'Sport', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000024', NULL, 'talk-show', 'Talk-Show', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000025', NULL, 'thriller', 'Thriller', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000026', NULL, 'war', 'War', 'SYSTEM', TRUE),
    ('10000000-0000-0000-0000-000000000027', NULL, 'western', 'Western', 'SYSTEM', TRUE)
ON CONFLICT (slug) DO UPDATE SET curated = TRUE;
-- [jooq ignore stop]

CREATE TABLE watchlist_tag_links (
    watchlist_id  UUID NOT NULL,
    parent_tag_id UUID NOT NULL,
    child_tag_id  UUID NOT NULL,
    PRIMARY KEY (watchlist_id, parent_tag_id, child_tag_id),
    FOREIGN KEY (watchlist_id, parent_tag_id) REFERENCES watchlist_tags(watchlist_id, tag_id) ON DELETE CASCADE,
    FOREIGN KEY (watchlist_id, child_tag_id)  REFERENCES watchlist_tags(watchlist_id, tag_id) ON DELETE CASCADE,
    CONSTRAINT chk_watchlist_tag_links_no_self CHECK (parent_tag_id <> child_tag_id)
);
