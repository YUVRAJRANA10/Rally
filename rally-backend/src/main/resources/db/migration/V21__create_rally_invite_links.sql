-- ============================================================
-- V21: Create Shareable Rally Invite Links Table
-- ============================================================

CREATE TABLE IF NOT EXISTS rally_invite_links (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    created_by  UUID NOT NULL REFERENCES users(id),
    token       VARCHAR(64) NOT NULL UNIQUE,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at  TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_active_invite_link_per_rally
    ON rally_invite_links (rally_id)
    WHERE is_active = TRUE;

CREATE INDEX IF NOT EXISTS idx_rally_invite_links_rally ON rally_invite_links(rally_id);
