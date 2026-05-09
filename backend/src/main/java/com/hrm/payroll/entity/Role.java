package com.hrm.payroll.entity;

import java.util.Arrays;

/**
 * Centralized role hierarchy and authorization policies.
 */
public enum Role {

    // System-level authority
    SUPER_ADMIN(40),

    // Company administration authority
    ADMIN(30),

    // HR operational authority
    HR_MANAGER(20),

    // Standard employee access
    EMPLOYEE(10);

    // Spring Security authority prefix
    public static final String AUTHORITY_PREFIX = "ROLE_";

    // User management access roles
    public static final String[] USER_REGISTRATION_ROLES =
            rolesAtOrAbove(HR_MANAGER);

    // Administrative access roles
    public static final String[] ADMINISTRATION_ROLES =
            rolesAtOrAbove(ADMIN);

    // Employee resource read access roles
    public static final String[] EMPLOYEE_READ_ROLES =
            rolesAtOrAbove(EMPLOYEE);

    // Employee resource write access roles
    public static final String[] EMPLOYEE_WRITE_ROLES =
            rolesAtOrAbove(HR_MANAGER);

    // Employee resource delete access roles
    public static final String[] EMPLOYEE_DELETE_ROLES =
            rolesAtOrAbove(ADMIN);

    // Role hierarchy level
    private final int rank;

    Role(int rank) {
        this.rank = rank;
    }

    // Returns Spring Security authority
    public String authority() {
        return AUTHORITY_PREFIX + name();
    }

    // Checks whether current role can create target role
    public boolean canCreate(Role requestedRole) {
        return isHigherThan(requestedRole);
    }

    // Checks whether current role meets minimum hierarchy level
    public boolean isAtLeast(Role minimumRole) {
        return rank >= minimumRole.rank;
    }

    // Checks whether current role has higher authority
    public boolean isHigherThan(Role otherRole) {
        return rank > otherRole.rank;
    }

    // Converts Spring Security authority to Role enum
    public static Role fromAuthority(String authority) {

        if (authority == null ||
                !authority.startsWith(AUTHORITY_PREFIX)) {

            throw new IllegalArgumentException(
                    "Invalid role authority"
            );
        }

        return Role.valueOf(
                authority.substring(AUTHORITY_PREFIX.length())
        );
    }

    // Returns roles at or above required hierarchy level
    private static String[] rolesAtOrAbove(Role minimumRole) {

        return Arrays.stream(values())
                .filter(role -> role.isAtLeast(minimumRole))
                .map(Role::name)
                .toArray(String[]::new);
    }
}