package com.hrm.payroll.service.impl;

import com.hrm.payroll.entity.Role;

/** Every question the chat search can answer. The model picks one; it cannot add to this list. */
enum ChatIntent {

    MY_LEAVE_BALANCE(Role.EMPLOYEE, "how many leave days the asker has left", "How many leave days do I have left?"),
    MY_LEAVE_REQUESTS(Role.EMPLOYEE, "the asker's own leave requests and their status", "What happened to my leave request?"),
    MY_PAYSLIP(Role.EMPLOYEE, "the asker's own salary or payslip", "What was my last salary?"),
    PENDING_LEAVES(Role.HR_MANAGER, "leave requests of employees waiting for approval", "Who is waiting for leave approval?"),
    DRAFT_PAYROLLS(Role.HR_MANAGER, "payrolls still in draft", "Which payrolls are still draft this month?"),
    FIND_EMPLOYEE(Role.HR_MANAGER, "look up an employee by name, email or department", "Find Nadia");

    private final Role minimumRole;
    private final String meaning;
    private final String example;

    ChatIntent(Role minimumRole, String meaning, String example) {
        this.minimumRole = minimumRole;
        this.meaning = meaning;
        this.example = example;
    }

    boolean allowedFor(Role role) {
        return role.isAtLeast(minimumRole);
    }

    String meaning() {
        return meaning;
    }

    String example() {
        return example;
    }
}
