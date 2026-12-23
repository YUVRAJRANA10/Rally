-- ============================================================
-- V22: Per-Rally Discord Webhook Integrations
-- ============================================================

CREATE TABLE IF NOT EXISTS rally_discord_webhooks (
    rally_id             UUID PRIMARY KEY REFERENCES rallies(id) ON DELETE CASCADE,
    webhook_url          VARCHAR(500) NOT NULL,
    enabled              BOOLEAN NOT NULL DEFAULT TRUE,
    notify_applications  BOOLEAN NOT NULL DEFAULT TRUE,
    notify_members       BOOLEAN NOT NULL DEFAULT TRUE,
    notify_tasks         BOOLEAN NOT NULL DEFAULT TRUE,
    notify_meetings      BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by           UUID NOT NULL REFERENCES users(id),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
