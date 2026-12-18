-- ============================================================
-- V16: Create Meetings Table & Single Active Meeting Constraint
-- ============================================================

CREATE TABLE IF NOT EXISTS meetings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    created_by      UUID NOT NULL REFERENCES users(id),
    ended_by        UUID REFERENCES users(id),
    livekit_room    VARCHAR(120) NOT NULL UNIQUE,
    title           VARCHAR(120),
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at        TIMESTAMPTZ,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_meetings_rally
    ON meetings(rally_id, started_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_one_active_meeting_per_rally
    ON meetings(rally_id)
    WHERE is_active = TRUE;
