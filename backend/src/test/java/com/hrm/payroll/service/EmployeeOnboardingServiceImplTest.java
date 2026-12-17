package com.hrm.payroll.service;

import com.hrm.payroll.dto.OnboardEmployeeRequest;
import com.hrm.payroll.dto.OnboardEmployeeResponse;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.PasswordResetToken;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.DuplicateResourceException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.repository.PasswordResetTokenRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.security.RoleSecurityService;
import com.hrm.payroll.service.impl.EmployeeOnboardingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import com.hrm.payroll.service.ReportingLine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeOnboardingServiceImplTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleSecurityService roleSecurityService;
    @Mock private EmailService emailService;
    @Mock private AuditService auditService;
    @Mock private ReportingLine reportingLine;

    private static final String PASSWORD = "Temp#Pass1";

    private EmployeeOnboardingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EmployeeOnboardingServiceImpl(employeeRepository, userRepository, tokenRepository,
                passwordEncoder, roleSecurityService, emailService, auditService, reportingLine);
        ReflectionTestUtils.setField(service, "invitationExpirationMs", 48L * 3_600_000L);
    }

    private OnboardEmployeeRequest request(boolean createAccount) {
        return OnboardEmployeeRequest.builder()
                .name("Rahim Uddin").email("  Rahim@Example.com ")
                .department("IT").designation("Dev").salary(new BigDecimal("50000"))
                .createAccount(createAccount).temporaryPassword(PASSWORD).build();
    }

    private void stubSaves() {
        // Lenient: creating an account for an existing employee never saves the employee.
        lenient().when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> {
            Employee e = inv.getArgument(0);
            e.setId(10L);
            return e;
        });
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(20L);
            return u;
        });
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(roleSecurityService.canCreateRole(any(), eq(Role.EMPLOYEE))).thenReturn(true);
    }

    @Test
    void withoutAnAccountOnlyTheEmployeeIsCreated() {
        when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));

        OnboardEmployeeResponse response = service.onboard(request(false));

        assertThat(response.accountCreated()).isFalse();
        assertThat(response.employee().getEmail()).isEqualTo("rahim@example.com");
        verifyNoInteractions(userRepository, emailService, tokenRepository);
        verify(auditService).record(eq(AuditAction.EMPLOYEE_CREATED), eq("EMPLOYEE"), any(), any());
    }

    @Test
    void withAnAccountTheEmailIsTheUsernameAndTheTemporaryPasswordMustBeReplaced() {
        stubSaves();

        OnboardEmployeeResponse response = service.onboard(request(true));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.getUsername()).isEqualTo("rahim@example.com");
        assertThat(user.getEmail()).isEqualTo("rahim@example.com");
        assertThat(user.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(user.getPassword()).isEqualTo("hashed");
        assertThat(user.isPasswordSet()).isTrue();
        assertThat(user.isMustChangePassword()).isTrue();
        assertThat(user.getEmployee().getId()).isEqualTo(10L);
        verify(passwordEncoder).encode(PASSWORD);
        assertThat(response.accountCreated()).isTrue();
        assertThat(response.invitationSent()).isFalse();
        assertThat(response.username()).isEqualTo("rahim@example.com");
        assertThat(response.employee().getInvitationPending()).isFalse();
    }

    @Test
    void noEmailIsSentAndTheAuditTrailNeverHoldsThePassword() {
        stubSaves();

        service.onboard(request(true));

        verifyNoInteractions(emailService, tokenRepository);
        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService, org.mockito.Mockito.atLeastOnce()).record(any(), any(), any(), details.capture());
        assertThat(details.getAllValues()).noneMatch(d -> d != null && d.contains(PASSWORD));
    }

    @Test
    void anAccountWithoutATemporaryPasswordIsRefusedBeforeAnythingIsSaved() {
        OnboardEmployeeRequest req = request(true);
        req.setTemporaryPassword("  ");

        assertThatThrownBy(() -> service.onboard(req)).isInstanceOf(BadRequestException.class);
        verify(employeeRepository, never()).save(any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void thePasswordIsNotNeededWhenNoAccountIsCreated() {
        when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
        OnboardEmployeeRequest req = request(false);
        req.setTemporaryPassword(null);

        assertThat(service.onboard(req).accountCreated()).isFalse();
    }

    @Test
    void anExistingEmployeeEmailIsRejectedBeforeAnythingIsSaved() {
        when(employeeRepository.existsByEmail("rahim@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.onboard(request(true)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void anExistingLoginEmailIsRejectedBeforeAnythingIsSaved() {
        when(userRepository.existsByEmail("rahim@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.onboard(request(true)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void aRoleTheCallerMayNotCreateIsRejectedBeforeAnythingIsSaved() {
        when(roleSecurityService.canCreateRole(any(), eq(Role.ADMIN))).thenReturn(false);
        OnboardEmployeeRequest req = request(true);
        req.setRole(Role.ADMIN);

        assertThatThrownBy(() -> service.onboard(req)).isInstanceOf(AccessDeniedException.class);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void theRoleIsNotCheckedWhenNoAccountIsCreated() {
        when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
        OnboardEmployeeRequest req = request(false);
        req.setRole(Role.ADMIN);

        service.onboard(req);

        verifyNoInteractions(roleSecurityService);
    }

    // ── account for an existing employee ─────────────────────────────────────

    private Employee existingEmployee(String email) {
        return Employee.builder().id(10L).name("Rahim Uddin").email(email).build();
    }

    @Test
    void createAccountForAnExistingEmployeeLinksItWithATemporaryPassword() {
        stubSaves();
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(existingEmployee("Rahim@Example.com")));

        OnboardEmployeeResponse response = service.createAccount(10L, null, PASSWORD);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("rahim@example.com");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(saved.getValue().isMustChangePassword()).isTrue();
        assertThat(saved.getValue().getEmployee().getId()).isEqualTo(10L);
        assertThat(response.accountCreated()).isTrue();
        assertThat(response.invitationSent()).isFalse();
        verifyNoInteractions(emailService);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void createAccountWithoutAPasswordIsRefused() {
        assertThatThrownBy(() -> service.createAccount(10L, null, null)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void createAccountIsRefusedWhenTheEmployeeAlreadyHasOne() {
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(existingEmployee("rahim@example.com")));
        when(userRepository.existsByEmployee_Id(10L)).thenReturn(true);

        assertThatThrownBy(() -> service.createAccount(10L, null, PASSWORD)).isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createAccountIsRefusedWhenTheEmailBelongsToAnotherAccount() {
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(existingEmployee("rahim@example.com")));
        when(userRepository.existsByEmail("rahim@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.createAccount(10L, null, PASSWORD)).isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createAccountIsRefusedWhenTheEmailIsTooLongForALoginName() {
        String longEmail = "a".repeat(95) + "@x.com";
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(existingEmployee(longEmail)));

        assertThatThrownBy(() -> service.createAccount(10L, null, PASSWORD)).isInstanceOf(BadRequestException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createAccountIsRefusedForARoleTheCallerMayNotCreate() {
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(existingEmployee("rahim@example.com")));
        when(roleSecurityService.canCreateRole(any(), eq(Role.ADMIN))).thenReturn(false);

        assertThatThrownBy(() -> service.createAccount(10L, Role.ADMIN, PASSWORD)).isInstanceOf(AccessDeniedException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createAccountForAnUnknownEmployeeIsNotFound() {
        when(employeeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createAccount(99L, null, PASSWORD)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ── resend ───────────────────────────────────────────────────────────────

    @Test
    void resendIssuesANewLinkForAnAccountWithoutAPassword() {
        Employee employee = Employee.builder().id(10L).name("Rahim").email("r@x.com").build();
        User user = User.builder().id(20L).username("r@x.com").email("r@x.com").passwordSet(false).build();
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.of(user));
        when(tokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.resendInvitation(10L);

        verify(tokenRepository).deleteActiveByUser(user);
        verify(emailService).sendAccountInvitationEmail(eq("r@x.com"), eq("Rahim"), anyString(), eq(48L));
        verify(auditService).record(eq(AuditAction.INVITATION_SENT), eq("USER"), eq("20"), contains("r@x.com"));
    }

    @Test
    void resendIsRefusedOnceThePasswordIsSet() {
        Employee employee = Employee.builder().id(10L).name("Rahim").email("r@x.com").build();
        User user = User.builder().id(20L).username("r@x.com").email("r@x.com").passwordSet(true).build();
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.resendInvitation(10L)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(emailService);
    }

    @Test
    void resendIsRefusedForAnEmployeeWithoutAnAccount() {
        Employee employee = Employee.builder().id(10L).name("Rahim").email("r@x.com").build();
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resendInvitation(10L)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void resendForAnUnknownEmployeeIsNotFound() {
        when(employeeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resendInvitation(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resendReportsAMailFailureToTheCaller() {
        Employee employee = Employee.builder().id(10L).name("Rahim").email("r@x.com").build();
        User user = User.builder().id(20L).username("r@x.com").email("r@x.com").passwordSet(false).build();
        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(userRepository.findByEmployee_Id(10L)).thenReturn(Optional.of(user));
        when(tokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("smtp down"))
                .when(emailService).sendAccountInvitationEmail(anyString(), anyString(), anyString(), anyLong());

        assertThatThrownBy(() -> service.resendInvitation(10L)).hasMessageContaining("smtp down");
    }

    @Test
    void theChosenManagerIsCheckedAndStored() {
        Employee boss = Employee.builder().id(1L).name("Boss").email("b@example.com").build();
        when(reportingLine.resolveManager(null, 1L)).thenReturn(boss);
        when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
        OnboardEmployeeRequest request = request(false);
        request.setManagerId(1L);

        OnboardEmployeeResponse response = service.onboard(request);

        assertThat(response.employee().getManagerId()).isEqualTo(1L);
    }
}
