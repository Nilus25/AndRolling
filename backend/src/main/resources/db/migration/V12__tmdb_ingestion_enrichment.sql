CREATE TABLE media_collections (
    tmdb_collection_id BIGINT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    poster_path VARCHAR(255),
    total_parts INT,
    fetched_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_media_collections_parts CHECK (total_parts IS NULL OR total_parts > 0),
    CONSTRAINT chk_media_collections_ttl CHECK (expires_at >= fetched_at)
);

ALTER TABLE media_items
    ADD COLUMN backdrop_path VARCHAR(255),
    ADD COLUMN tagline VARCHAR(500),
    ADD COLUMN trailer_youtube_key VARCHAR(32),
    ADD COLUMN tmdb_popularity NUMERIC(10, 3),
    ADD COLUMN number_of_seasons INT,
    ADD COLUMN number_of_episodes INT,
    ADD COLUMN series_status VARCHAR(32),
    ADD COLUMN awards_text VARCHAR(500),
    ADD COLUMN tmdb_collection_id BIGINT REFERENCES media_collections(tmdb_collection_id) ON DELETE SET NULL,
    ADD COLUMN collection_position INT,
    ADD COLUMN tmdb_enriched_at TIMESTAMPTZ,
    ADD COLUMN tmdb_expires_at TIMESTAMPTZ;

ALTER TABLE media_items
    ADD CONSTRAINT chk_media_items_popularity CHECK (tmdb_popularity IS NULL OR tmdb_popularity >= 0),
    ADD CONSTRAINT chk_media_items_seasons CHECK (number_of_seasons IS NULL OR number_of_seasons >= 0),
    ADD CONSTRAINT chk_media_items_episodes CHECK (number_of_episodes IS NULL OR number_of_episodes >= 0),
    ADD CONSTRAINT chk_media_items_collection_pos CHECK (collection_position IS NULL OR collection_position > 0),
    ADD CONSTRAINT chk_media_items_tmdb_ttl CHECK (
        tmdb_expires_at IS NULL OR tmdb_enriched_at IS NULL OR tmdb_expires_at >= tmdb_enriched_at
    );

CREATE INDEX idx_media_items_collection ON media_items(tmdb_collection_id);
CREATE INDEX idx_media_items_tmdb_expires ON media_items(tmdb_expires_at);
CREATE INDEX idx_media_items_popularity ON media_items(tmdb_popularity);

CREATE TABLE people (
    id UUID PRIMARY KEY,
    tmdb_person_id BIGINT NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    profile_path VARCHAR(255)
);

CREATE INDEX idx_people_name ON people(name);

CREATE TABLE media_credits (
    media_id UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    person_id UUID NOT NULL REFERENCES people(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,
    billing_order SMALLINT,
    PRIMARY KEY (media_id, person_id, role),
    CONSTRAINT chk_media_credits_role CHECK (
        role IN ('ACTOR', 'CREATOR', 'DIRECTOR', 'DIRECTOR_OF_PHOTOGRAPHY', 'ORIGINAL_MUSIC_COMPOSER', 'WRITER')
    )
);

CREATE INDEX idx_media_credits_person_role ON media_credits(person_id, role);

CREATE TABLE studios (
    id UUID PRIMARY KEY,
    tmdb_company_id BIGINT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    name VARCHAR(255) NOT NULL,
    logo_path VARCHAR(255),
    CONSTRAINT uq_studios_kind_tmdb_id UNIQUE (kind, tmdb_company_id),
    CONSTRAINT chk_studios_kind CHECK (kind IN ('PRODUCTION', 'NETWORK'))
);

CREATE TABLE media_studios (
    media_id UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    studio_id UUID NOT NULL REFERENCES studios(id) ON DELETE CASCADE,
    PRIMARY KEY (media_id, studio_id)
);

CREATE INDEX idx_media_studios_studio ON media_studios(studio_id, media_id);

CREATE TABLE watch_providers (
    tmdb_provider_id INT PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    logo_path VARCHAR(255)
);

CREATE TABLE media_watch_regions (
    media_id UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    region_code CHAR(2) NOT NULL,
    justwatch_link VARCHAR(512),
    fetched_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (media_id, region_code),
    CONSTRAINT chk_media_watch_regions_ttl CHECK (expires_at >= fetched_at)
);

CREATE INDEX idx_media_watch_regions_expires ON media_watch_regions(expires_at);

CREATE TABLE media_watch_providers (
    media_id UUID NOT NULL,
    region_code CHAR(2) NOT NULL,
    tmdb_provider_id INT NOT NULL REFERENCES watch_providers(tmdb_provider_id) ON DELETE CASCADE,
    monetization_type VARCHAR(16) NOT NULL DEFAULT 'FLATRATE',
    PRIMARY KEY (media_id, region_code, tmdb_provider_id, monetization_type),
    CONSTRAINT fk_media_watch_providers_region
        FOREIGN KEY (media_id, region_code) REFERENCES media_watch_regions(media_id, region_code) ON DELETE CASCADE,
    CONSTRAINT chk_media_watch_providers_type
        CHECK (monetization_type IN ('FLATRATE', 'FREE', 'ADS', 'RENT', 'BUY'))
);

CREATE INDEX idx_media_watch_providers_lookup
    ON media_watch_providers(region_code, monetization_type, tmdb_provider_id, media_id);

CREATE TABLE tags (
    id UUID PRIMARY KEY,
    tmdb_keyword_id BIGINT UNIQUE,
    slug VARCHAR(64) NOT NULL UNIQUE,
    label VARCHAR(64) NOT NULL,
    source VARCHAR(16) NOT NULL,
    CONSTRAINT chk_tags_source CHECK (source IN ('SYSTEM', 'USER'))
);

CREATE TABLE title_tags (
    media_id UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    tag_id UUID NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
    vote_score INT NOT NULL DEFAULT 0,
    PRIMARY KEY (media_id, tag_id)
);

CREATE INDEX idx_title_tags_tag ON title_tags(tag_id, media_id);

CREATE TABLE tag_votes (
    media_id UUID NOT NULL,
    tag_id UUID NOT NULL,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vote SMALLINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (media_id, tag_id, user_id),
    CONSTRAINT fk_tag_votes_title_tag
        FOREIGN KEY (media_id, tag_id) REFERENCES title_tags(media_id, tag_id) ON DELETE CASCADE,
    CONSTRAINT chk_tag_votes_value CHECK (vote IN (-1, 1))
);
