-- ============================================================
-- V8: Create Invitations Table
-- ============================================================

CREATE TABLE IF NOT EXISTS invitations (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id     UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    invitee_id   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    invited_by   UUID NOT NULL REFERENCES users(id),
    open_role_id UUID REFERENCES open_roles(id) ON DELETE SET NULL,
    message      TEXT,
    status       VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    expires_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_invitation_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'CANCELLED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_one_pending_invitation_per_user
    ON invitations (rally_id, invitee_id)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_invitations_rally ON invitations(rally_id);
CREATE INDEX IF NOT EXISTS idx_invitations_invitee ON invitations(invitee_id);
CREATE INDEX IF NOT EXISTS idx_invitations_pending ON invitations(invitee_id, status) WHERE status = 'PENDING';
