-- =============================================================================
-- V4: support creating login accounts for employees through an email invitation.
--
-- * users.username is widened so a person's email address can be their username.
--   (users.email is already 120 characters.)
-- * users.password_set is false for an account that was created by HR and whose owner
--   has not chosen a password yet. Existing accounts all have a password.
-- =============================================================================

ALTER TABLE users ALTER COLUMN username TYPE VARCHAR(120);

ALTER TABLE users ADD COLUMN password_set BOOLEAN NOT NULL DEFAULT TRUE;
