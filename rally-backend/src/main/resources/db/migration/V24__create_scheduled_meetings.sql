-- ============================================================
-- V24: Scheduled Meetings & Calendar Invites
-- ============================================================

CREATE TABLE IF NOT EXISTS scheduled_meetings (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id           UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    created_by         UUID NOT NULL REFERENCES users(id),
    title              VARCHAR(140) NOT NULL,
    notes              VARCHAR(1000),
    scheduled_at       TIMESTAMPTZ NOT NULL,
    duration_minutes   INTEGER NOT NULL DEFAULT 30,
    status             VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    started_meeting_id UUID REFERENCES meetings(id) ON DELETE SET NULL,
    cancelled_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_scheduled_meeting_status
        CHECK (status IN ('SCHEDULED', 'STARTED', 'CANCELLED')),
    CONSTRAINT chk_scheduled_meeting_duration
        CHECK (duration_minutes BETWEEN 15 AND 480)
);

CREATE INDEX IF NOT EXISTS idx_scheduled_meetings_rally_time
    ON scheduled_meetings(rally_id, status, scheduled_at);
