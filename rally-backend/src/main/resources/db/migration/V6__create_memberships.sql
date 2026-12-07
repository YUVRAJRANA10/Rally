-- ============================================================
-- V6: Create Memberships Table
-- ============================================================

CREATE TABLE IF NOT EXISTS memberships (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id         UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role             VARCHAR(10) NOT NULL DEFAULT 'MEMBER',
    open_role_id     UUID REFERENCES open_roles(id) ON DELETE SET NULL,
    joined_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    left_at          TIMESTAMPTZ,
    is_active        BOOLEAN NOT NULL GENERATED ALWAYS AS (left_at IS NULL) STORED,
    departure_reason VARCHAR(20),
    last_read_at     TIMESTAMPTZ,

    CONSTRAINT chk_role_values CHECK (role IN ('OWNER', 'MEMBER'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_one_active_membership_per_user
    ON memberships (rally_id, user_id)
    WHERE left_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_memberships_rally ON memberships(rally_id) WHERE left_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_memberships_user ON memberships(user_id) WHERE left_at IS NULL;
