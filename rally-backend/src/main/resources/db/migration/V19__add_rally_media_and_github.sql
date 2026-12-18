-- ============================================================
-- V19: Rally Branding Logo, Project Showcase Media & GitHub Repo Linkage
-- ============================================================

ALTER TABLE rallies
    ADD COLUMN IF NOT EXISTS logo_url VARCHAR(2048),
    ADD COLUMN IF NOT EXISTS github_repo VARCHAR(200);

CREATE TABLE IF NOT EXISTS rally_media (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id      UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    image_url     VARCHAR(2048) NOT NULL,
    caption       VARCHAR(160),
    display_order INT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_rally_media_rally
    ON rally_media(rally_id, display_order ASC);
