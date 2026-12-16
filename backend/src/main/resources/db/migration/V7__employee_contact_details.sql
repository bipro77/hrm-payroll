-- =============================================================================
-- V7: contact details that employees keep up to date on their own profile.
--
-- All optional, so existing employees need no values.
-- =============================================================================

ALTER TABLE employees ADD COLUMN phone VARCHAR(20);
ALTER TABLE employees ADD COLUMN address VARCHAR(255);
ALTER TABLE employees ADD COLUMN emergency_contact_name VARCHAR(100);
ALTER TABLE employees ADD COLUMN emergency_contact_phone VARCHAR(20);
