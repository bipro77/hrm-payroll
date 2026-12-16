package com.hrm.payroll.dto;

import java.util.List;

/** Whether chat search is on, and questions this user can try. */
public record ChatAvailability(boolean available, List<String> examples) {
}
