package com.hrm.payroll.dto;

/** The one definition of an acceptable password, shared by every request that sets one. */
public final class PasswordRules {

    public static final String COMPLEXITY_REGEX = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$";
    public static final String COMPLEXITY_MESSAGE =
            "Password must include uppercase, lowercase, number, and special character";
    public static final String LENGTH_MESSAGE = "Password must be between 8 and 72 characters";

    private PasswordRules() {
    }
}
