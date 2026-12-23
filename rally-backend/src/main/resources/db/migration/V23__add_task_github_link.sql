-- ============================================================
-- V23: Link Tasks to GitHub Issues & Pull Requests (Tier 1)
-- ============================================================

ALTER TABLE tasks
    ADD COLUMN IF NOT EXISTS github_repo         VARCHAR(150),
    ADD COLUMN IF NOT EXISTS github_issue_number INTEGER,
    ADD COLUMN IF NOT EXISTS github_pr_number    INTEGER,
    ADD COLUMN IF NOT EXISTS github_url          VARCHAR(500),
    ADD COLUMN IF NOT EXISTS github_state        VARCHAR(20);

CREATE UNIQUE INDEX IF NOT EXISTS uk_tasks_rally_github_issue
    ON tasks (rally_id, github_repo, github_issue_number)
    WHERE github_repo IS NOT NULL AND github_issue_number IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_tasks_rally_github_repo
    ON tasks (rally_id, github_repo)
    WHERE github_repo IS NOT NULL;
