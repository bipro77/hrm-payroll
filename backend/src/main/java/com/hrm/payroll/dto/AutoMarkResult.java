package com.hrm.payroll.dto;

import java.time.LocalDate;

/** What one auto-marking run did for a single day. */
public record AutoMarkResult(LocalDate date, int markedAbsent, int markedOnLeave) {}
