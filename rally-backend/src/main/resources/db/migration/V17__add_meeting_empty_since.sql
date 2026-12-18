-- ============================================================
-- V17: Track Empty-Room Start Time for Automatic Meeting Close
-- ============================================================

ALTER TABLE meetings
    ADD COLUMN IF NOT EXISTS empty_since TIMESTAMPTZ;
