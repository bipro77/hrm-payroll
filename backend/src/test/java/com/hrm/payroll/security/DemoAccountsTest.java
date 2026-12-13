package com.hrm.payroll.security;

import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoAccountsTest {

    private final UserRepository users = mock(UserRepository.class);

    @Test
    void nobodyIsReadOnlyByDefault() {
        DemoAccounts accounts = new DemoAccounts(new String[0], users);

        assertThat(accounts.isReadOnly("demo.hr")).isFalse();
        assertThat(accounts.isReadOnly(null)).isFalse();
    }

    @Test
    void matchesConfiguredNamesIgnoringCaseAndSpaces() {
        DemoAccounts accounts = new DemoAccounts(new String[]{" demo.HR ", ""}, users);

        assertThat(accounts.isReadOnly("Demo.hr")).isTrue();
        assertThat(accounts.isReadOnly("demo.employee")).isFalse();
        assertThat(accounts.isReadOnly("")).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SUPER_ADMIN", "ADMIN"})
    void refusesToStartWhenAnAdministratorIsListed(Role role) {
        when(users.findByUsername("boss")).thenReturn(Optional.of(User.builder().role(role).build()));

        assertThatThrownBy(() -> new DemoAccounts(new String[]{"boss"}, users).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("boss");
    }

    @Test
    void startsWhenTheListedAccountIsNotAnAdministrator() {
        when(users.findByUsername("demo.hr"))
                .thenReturn(Optional.of(User.builder().role(Role.HR_MANAGER).build()));

        assertThatCode(() -> new DemoAccounts(new String[]{"demo.hr"}, users).run(null))
                .doesNotThrowAnyException();
    }
}
