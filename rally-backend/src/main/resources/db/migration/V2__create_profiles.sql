-- ============================================================
-- V2: Create User Profiles Table
-- ============================================================

CREATE TABLE IF NOT EXISTS user_profiles (
    user_id       UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    display_name  VARCHAR(80) NOT NULL,
    bio           TEXT,
    avatar_url    VARCHAR(2048),
    github_url    VARCHAR(2048),
    portfolio_url VARCHAR(2048),
    availability  VARCHAR(30),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
