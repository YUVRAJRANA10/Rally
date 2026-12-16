-- ============================================================
-- V11: Create Resources Table
-- ============================================================

CREATE TABLE IF NOT EXISTS resources (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    added_by    UUID NOT NULL REFERENCES users(id),
    title       VARCHAR(200) NOT NULL,
    url         VARCHAR(2048) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_resources_rally ON resources(rally_id);
