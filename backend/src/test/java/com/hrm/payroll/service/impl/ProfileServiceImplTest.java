package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.ContactDetails;
import com.hrm.payroll.dto.ProfileResponse;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuditService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProfileServiceImplTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final ProfileServiceImpl service = new ProfileServiceImpl(users, audit);

    private final Employee employee = Employee.builder()
            .id(7L).name("Arif Hossain").email("arif@example.test").salary(new BigDecimal("5000")).build();

    private void account(Employee linked) {
        when(users.findByUsername("arif")).thenReturn(Optional.of(User.builder()
                .username("arif").email("arif@example.test").role(Role.EMPLOYEE).employee(linked).build()));
    }

    @Test
    void showsAnAccountWithoutAnEmployeeRecord() {
        account(null);

        ProfileResponse profile = service.getProfile("arif");

        assertThat(profile.role()).isEqualTo("EMPLOYEE");
        assertThat(profile.employee()).isNull();
    }

    @Test
    void savesTrimmedDetailsAndKeepsThemOutOfTheAuditTrail() {
        account(employee);

        ProfileResponse profile = service.updateContact("arif",
                new ContactDetails(" +880 1700-000000 ", "  Dhaka  ", " ", null));

        assertThat(employee.getPhone()).isEqualTo("+880 1700-000000");
        assertThat(employee.getEmergencyContactName()).isNull();
        assertThat(profile.employee().contact().address()).isEqualTo("Dhaka");
        assertThat(employee.getSalary()).isEqualByComparingTo("5000");
        verify(audit).record(eq(AuditAction.PROFILE_CONTACT_UPDATED), eq("Employee"), eq("7"),
                eq("Updated own contact details"));
    }

    @Test
    void savingWithoutAChangeIsNotRecorded() {
        account(employee);

        service.updateContact("arif", new ContactDetails("", "", null, null));

        verifyNoInteractions(audit);
    }

    @Test
    void anAccountWithoutAnEmployeeRecordCannotSave() {
        account(null);

        assertThatThrownBy(() -> service.updateContact("arif", new ContactDetails("", "", "", "")))
                .isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "123", "+88017000000000000000000", "<script>"})
    void refusesAPhoneNumberThatIsNotOne(String phone) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new ContactDetails(phone, null, null, phone)))
                    .hasSize(2);
        }
    }
}
