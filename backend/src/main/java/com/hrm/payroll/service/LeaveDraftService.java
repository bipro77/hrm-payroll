package com.hrm.payroll.service;

import com.hrm.payroll.dto.LeaveDraftResponse;

/** Turns a sentence into leave form values. It never saves a leave. */
public interface LeaveDraftService {

    boolean isAvailable();

    LeaveDraftResponse draft(String username, String text);
}
