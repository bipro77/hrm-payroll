-- =============================================================================
-- V2: remove the legacy users.enabled column.
--
-- Older development databases were created by Hibernate before the entity
-- used `active` as the single account flag. The column is NOT NULL with no
-- default and nothing maps to it, so every user insert fails. A fresh database
-- from V1 never had it, so IF EXISTS keeps this a no-op there.
-- =============================================================================

ALTER TABLE users DROP COLUMN IF EXISTS enabled;
