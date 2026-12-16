-- ============================================================
-- V12: Create Activity Events Table
-- ============================================================

CREATE TABLE IF NOT EXISTS activity_events (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id   UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    actor_id   UUID REFERENCES users(id) ON DELETE SET NULL,
    event_type VARCHAR(60) NOT NULL,
    summary    TEXT NOT NULL,
    metadata   JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_activity_rally ON activity_events(rally_id, created_at DESC);
