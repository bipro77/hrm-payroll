package com.hrm.payroll.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RoleTest {

    @Test
    void roleCreationFollowsCompanyHierarchy() {
        assertThat(Role.SUPER_ADMIN.canCreate(Role.ADMIN)).isTrue();
        assertThat(Role.ADMIN.canCreate(Role.HR_MANAGER)).isTrue();
        assertThat(Role.HR_MANAGER.canCreate(Role.EMPLOYEE)).isTrue();

        assertThat(Role.ADMIN.canCreate(Role.SUPER_ADMIN)).isFalse();
        assertThat(Role.ADMIN.canCreate(Role.ADMIN)).isFalse();
        assertThat(Role.EMPLOYEE.canCreate(Role.HR_MANAGER)).isFalse();
    }

    @Test
    void permissionGroupsAreDerivedFromMinimumHierarchyLevel() {
        assertThat(Role.ADMINISTRATION_ROLES)
                .containsExactly(Role.SUPER_ADMIN.name(), Role.ADMIN.name());
        assertThat(Role.USER_REGISTRATION_ROLES)
                .containsExactly(Role.SUPER_ADMIN.name(), Role.ADMIN.name(), Role.HR_MANAGER.name());
        assertThat(Role.EMPLOYEE_WRITE_ROLES)
                .containsExactly(Role.SUPER_ADMIN.name(), Role.ADMIN.name(), Role.HR_MANAGER.name());
        assertThat(Role.EMPLOYEE_READ_ROLES)
                .containsExactly(
                        Role.SUPER_ADMIN.name(),
                        Role.ADMIN.name(),
                        Role.HR_MANAGER.name(),
                        Role.EMPLOYEE.name()
                );
    }
}
