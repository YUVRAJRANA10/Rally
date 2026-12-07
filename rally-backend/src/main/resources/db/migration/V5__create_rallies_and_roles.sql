-- ============================================================
-- V5: Create Rallies, Open Roles, and Role Skills Tables
-- ============================================================

CREATE TABLE IF NOT EXISTS rallies (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id             UUID NOT NULL REFERENCES users(id),
    title                VARCHAR(120) NOT NULL,
    description          TEXT NOT NULL,
    category             VARCHAR(30) NOT NULL,
    status               VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    recruitment_status   VARCHAR(10) NOT NULL DEFAULT 'OPEN',
    max_members          INT NOT NULL CHECK (max_members BETWEEN 2 AND 50),
    current_member_count INT NOT NULL DEFAULT 1 CHECK (current_member_count >= 0),
    recruitment_deadline TIMESTAMPTZ,
    project_deadline     TIMESTAMPTZ,
    is_public            BOOLEAN NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_capacity CHECK (current_member_count <= max_members),
    CONSTRAINT chk_status_values CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED', 'ARCHIVED')),
    CONSTRAINT chk_recruitment_values CHECK (recruitment_status IN ('OPEN', 'CLOSED')),
    CONSTRAINT chk_category_values CHECK (category IN ('HACKATHON', 'ACADEMIC', 'STARTUP', 'OPEN_SOURCE'))
);

CREATE INDEX IF NOT EXISTS idx_rallies_status ON rallies(status);
CREATE INDEX IF NOT EXISTS idx_rallies_category ON rallies(category);
CREATE INDEX IF NOT EXISTS idx_rallies_recruitment ON rallies(recruitment_status);
CREATE INDEX IF NOT EXISTS idx_rallies_owner ON rallies(owner_id);
CREATE INDEX IF NOT EXISTS idx_rallies_fts ON rallies USING GIN (
    to_tsvector('english', title || ' ' || description)
);

CREATE TABLE IF NOT EXISTS open_roles (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id     UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    title        VARCHAR(80) NOT NULL,
    description  TEXT,
    slots_total  INT NOT NULL DEFAULT 1 CHECK (slots_total > 0),
    slots_filled INT NOT NULL DEFAULT 0 CHECK (slots_filled >= 0),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_slots_not_exceeded CHECK (slots_filled <= slots_total)
);

CREATE INDEX IF NOT EXISTS idx_open_roles_rally ON open_roles(rally_id);

CREATE TABLE IF NOT EXISTS role_skills (
    role_id  UUID NOT NULL REFERENCES open_roles(id) ON DELETE CASCADE,
    skill_id INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, skill_id)
);

CREATE INDEX IF NOT EXISTS idx_role_skills_skill ON role_skills(skill_id);
