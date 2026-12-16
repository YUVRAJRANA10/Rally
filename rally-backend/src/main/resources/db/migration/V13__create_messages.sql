-- ============================================================
-- V13: Create Chat Messages Table
-- ============================================================

CREATE TABLE IF NOT EXISTS messages (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id   UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    sender_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content    TEXT NOT NULL CHECK (length(content) > 0 AND length(content) <= 4000),
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    edited_at  TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_messages_rally_time
    ON messages(rally_id, created_at DESC);
