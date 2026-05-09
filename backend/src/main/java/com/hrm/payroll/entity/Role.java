package com.hrm.payroll.entity;

public enum Role {
    SUPER_ADMIN(40),
    ADMIN(30),
    HR_MANAGER(20),
    EMPLOYEE(10);

    public static final String AUTHORITY_PREFIX = "ROLE_";

    public static final String[] USER_REGISTRATION_ROLES = rolesAtOrAbove(HR_MANAGER);
    public static final String[] ADMINISTRATION_ROLES = rolesAtOrAbove(ADMIN);
    public static final String[] EMPLOYEE_READ_ROLES = rolesAtOrAbove(EMPLOYEE);
    public static final String[] EMPLOYEE_WRITE_ROLES = rolesAtOrAbove(HR_MANAGER);
    public static final String[] EMPLOYEE_DELETE_ROLES = rolesAtOrAbove(ADMIN);

    private final int rank;

    Role(int rank) {
        this.rank = rank;
    }

    public String authority() {
        return AUTHORITY_PREFIX + name();
    }

    public boolean canCreate(Role requestedRole) {
        return isHigherThan(requestedRole);
    }

    public boolean isAtLeast(Role minimumRole) {
        return rank >= minimumRole.rank;
    }

    public boolean isHigherThan(Role otherRole) {
        return rank > otherRole.rank;
    }

    public static Role fromAuthority(String authority) {
        if (authority == null || !authority.startsWith(AUTHORITY_PREFIX)) {
            throw new IllegalArgumentException("Invalid role authority");
        }

        return Role.valueOf(authority.substring(AUTHORITY_PREFIX.length()));
    }

    private static String[] rolesAtOrAbove(Role minimumRole) {
        return java.util.Arrays.stream(values())
                .filter(role -> role.isAtLeast(minimumRole))
                .map(Role::name)
                .toArray(String[]::new);
    }
}
