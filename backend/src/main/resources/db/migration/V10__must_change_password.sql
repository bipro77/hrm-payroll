-- =============================================================================
-- V10: an account that HR created with a temporary password must have that password
-- replaced by its owner before anything else can be done with it.
-- Existing accounts are unaffected.
-- =============================================================================

ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
