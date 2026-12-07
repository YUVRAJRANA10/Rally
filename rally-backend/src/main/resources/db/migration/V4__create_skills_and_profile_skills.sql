-- ============================================================
-- V4: Create Skills Catalog & Profile Skills Join Table
-- ============================================================

CREATE TABLE IF NOT EXISTS skills (
    id         SERIAL PRIMARY KEY,
    name       VARCHAR(80) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS profile_skills (
    profile_user_id UUID NOT NULL REFERENCES user_profiles(user_id) ON DELETE CASCADE,
    skill_id        INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    PRIMARY KEY (profile_user_id, skill_id)
);

CREATE INDEX IF NOT EXISTS idx_profile_skills_skill ON profile_skills(skill_id);

INSERT INTO skills (name) VALUES
    ('java'),
    ('spring-boot'),
    ('python'),
    ('javascript'),
    ('typescript'),
    ('react'),
    ('nextjs'),
    ('nodejs'),
    ('postgresql'),
    ('mysql'),
    ('mongodb'),
    ('redis'),
    ('docker'),
    ('kubernetes'),
    ('aws'),
    ('machine-learning'),
    ('deep-learning'),
    ('pytorch'),
    ('tensorflow'),
    ('flutter'),
    ('react-native'),
    ('go'),
    ('rust'),
    ('c++'),
    ('ui-ux-design'),
    ('figma'),
    ('product-management'),
    ('devops'),
    ('graphql'),
    ('rest-api')
ON CONFLICT (name) DO NOTHING;
