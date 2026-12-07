-- =============================================================================
-- V5: payroll now deducts days marked ABSENT in attendance.
--
-- Payrolls generated before this change keep 0 here, so their stored totals stay correct.
-- =============================================================================

ALTER TABLE payrolls ADD COLUMN absent_days      NUMERIC(5, 1)  NOT NULL DEFAULT 0;
ALTER TABLE payrolls ADD COLUMN absent_deduction NUMERIC(15, 2) NOT NULL DEFAULT 0;
