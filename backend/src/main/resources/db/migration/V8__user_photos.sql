-- =============================================================================
-- V8: one profile picture per account.
--
-- Kept apart from users so that loading an account never loads image bytes.
-- The application stores only small JPEGs it has produced itself.
-- =============================================================================

CREATE TABLE user_photos (
    user_id    BIGINT       PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    image      BYTEA        NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL
);
