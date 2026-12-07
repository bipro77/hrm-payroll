-- =============================================================================
-- V6: employees get a joining date, so days before it are never marked absent.
--
-- Existing employees keep the date their record was created.
-- =============================================================================

ALTER TABLE employees ADD COLUMN joining_date DATE;

UPDATE employees SET joining_date = COALESCE(created_at::date, CURRENT_DATE);
