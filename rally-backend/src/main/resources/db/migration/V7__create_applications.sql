-- ============================================================
-- V7: Create Applications Table
-- ============================================================

CREATE TABLE IF NOT EXISTS applications (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id     UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    applicant_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    open_role_id UUID REFERENCES open_roles(id) ON DELETE SET NULL,
    message      TEXT,
    status       VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    reviewed_by  UUID REFERENCES users(id),
    reviewed_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_application_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_one_pending_application_per_user
    ON applications (rally_id, applicant_id)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_applications_rally ON applications(rally_id);
CREATE INDEX IF NOT EXISTS idx_applications_user ON applications(applicant_id);
CREATE INDEX IF NOT EXISTS idx_applications_pending ON applications(rally_id, status) WHERE status = 'PENDING';
