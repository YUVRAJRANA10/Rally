-- Add globally unique @username handles to user_profiles and backfill existing accounts safely.

ALTER TABLE user_profiles
    ADD COLUMN IF NOT EXISTS username VARCHAR(30);

WITH cleaned AS (
    SELECT
        user_id,
        updated_at,
        COALESCE(
            NULLIF(TRIM(BOTH '-_' FROM REGEXP_REPLACE(LOWER(display_name), '[^a-z0-9]+', '-', 'g')), ''),
            'builder'
        ) AS raw_slug
    FROM user_profiles
    WHERE username IS NULL
),
bounded AS (
    SELECT
        user_id,
        updated_at,
        CASE
            WHEN LENGTH(TRIM(BOTH '-_' FROM LEFT(raw_slug, 30))) >= 3
                THEN TRIM(BOTH '-_' FROM LEFT(raw_slug, 30))
            ELSE RPAD(COALESCE(NULLIF(TRIM(BOTH '-_' FROM LEFT(raw_slug, 30)), ''), 'builder'), 3, '0')
        END AS clean_slug,
        COALESCE(NULLIF(TRIM(BOTH '-_' FROM LEFT(raw_slug, 17)), ''), 'builder') AS prefix_slug
    FROM cleaned
),
ranked AS (
    SELECT
        user_id,
        clean_slug,
        prefix_slug,
        ROW_NUMBER() OVER (PARTITION BY clean_slug ORDER BY updated_at ASC, user_id ASC) AS rn,
        SUBSTR(REPLACE(user_id::text, '-', ''), 1, 6) AS short_id
    FROM bounded
)
UPDATE user_profiles up
SET username = CASE
    WHEN r.rn = 1 AND NOT EXISTS (
        SELECT 1 FROM user_profiles existing WHERE LOWER(existing.username) = r.clean_slug
    ) THEN r.clean_slug
    ELSE r.prefix_slug || '-' || r.rn::text || '-' || r.short_id
END
FROM ranked r
WHERE up.user_id = r.user_id
  AND up.username IS NULL;

ALTER TABLE user_profiles
    ALTER COLUMN username SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_profiles_username_lower
    ON user_profiles (LOWER(username));
