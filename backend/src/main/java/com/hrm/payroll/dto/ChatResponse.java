package com.hrm.payroll.dto;

import java.util.List;

/**
 * An answer built from the database.
 *
 * @param answer one sentence
 * @param items  details under it, possibly empty
 * @param link   the app page where the answer can be checked, or null
 */
public record ChatResponse(String answer, List<String> items, String link) {
}
