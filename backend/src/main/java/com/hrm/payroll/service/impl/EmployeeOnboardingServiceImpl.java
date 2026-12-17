package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.EmployeeDto;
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
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.EmailService;
import com.hrm.payroll.service.EmployeeOnboardingService;
import com.hrm.payroll.service.ReportingLine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Creates employees together with their login accounts.
 *
 * The username of an account is the employee's email address. HR chooses a temporary password
 * and tells the employee outside the system; the account is marked so the employee must replace it
 * at the first sign-in. No email is sent, which keeps onboarding working without SMTP.
 *
 * The emailed invitation (a link to choose a password, the same token table and endpoint as
 * "forgot password") is switched off for now but kept: {@link #resendInvitation} still serves
 * accounts created that way, and {@link #issueAndSend} is ready to be used again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeOnboardingServiceImpl implements EmployeeOnboardingService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleSecurityService roleSecurityService;
    private final EmailService emailService;
    private final AuditService auditService;
    private final ReportingLine reportingLine;

    /** Keeps the email usable as a username and as the audit actor name (VARCHAR 100). */
    private static final int MAX_LOGIN_EMAIL_LENGTH = 100;

    @Value("${auth.invitation.expiration-ms:172800000}")
    private long invitationExpirationMs;

    @Override
    @Transactional
    public OnboardEmployeeResponse onboard(OnboardEmployeeRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        Role role = request.getRole() != null ? request.getRole() : Role.EMPLOYEE;

        if (employeeRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An employee with this email already exists");
        }
        if (request.isCreateAccount()) {
            requirePassword(request.getTemporaryPassword());
            if (userRepository.existsByEmail(email) || userRepository.existsByUsername(email)) {
                throw new DuplicateResourceException("A login account with this email already exists");
            }
            assertCanCreateRole(role);
        }

        Employee employee = employeeRepository.save(Employee.builder()
                .name(request.getName().trim())
                .email(email)
                .department(request.getDepartment())
                .designation(request.getDesignation())
                .salary(request.getSalary())
                .joiningDate(request.getJoiningDate() != null ? request.getJoiningDate() : LocalDate.now())
                .manager(request.getManagerId() != null
                        ? reportingLine.resolveManager(null, request.getManagerId()) : null)
                .build());
        auditService.record(AuditAction.EMPLOYEE_CREATED, "EMPLOYEE", String.valueOf(employee.getId()),
                "account=" + request.isCreateAccount());

        EmployeeDto dto = toDto(employee, request.isCreateAccount());
        if (!request.isCreateAccount()) {
            return new OnboardEmployeeResponse(dto, false, false, null);
        }

        User user = saveAccount(employee, email, role, request.getTemporaryPassword());
        return new OnboardEmployeeResponse(dto, true, false, user.getUsername());
    }

    @Override
    @Transactional
    public OnboardEmployeeResponse createAccount(Long employeeId, Role requestedRole, String temporaryPassword) {
        requirePassword(temporaryPassword);
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        Role role = requestedRole != null ? requestedRole : Role.EMPLOYEE;
        String email = employee.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmployee_Id(employeeId)) {
            throw new DuplicateResourceException("This employee already has a login account");
        }
        if (email.length() > MAX_LOGIN_EMAIL_LENGTH) {
            throw new BadRequestException("The employee's email is too long to be used as a login name (max "
                    + MAX_LOGIN_EMAIL_LENGTH + " characters). Shorten it first.");
        }
        if (userRepository.existsByEmail(email) || userRepository.existsByUsername(email)) {
            throw new DuplicateResourceException(
                    "A login account with this email already exists. An admin can link it to the employee instead.");
        }
        assertCanCreateRole(role);

        User user = saveAccount(employee, email, role, temporaryPassword);
        return new OnboardEmployeeResponse(toDto(employee, true), true, false, user.getUsername());
    }

    @Override
    @Transactional
    public void resendInvitation(Long employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        User user = userRepository.findByEmployee_Id(employeeId)
                .orElseThrow(() -> new BadRequestException("This employee has no login account"));

        if (user.isPasswordSet()) {
            throw new BadRequestException(
                    "This employee has already chosen a password. They can use 'Forgot password' if needed.");
        }

        // Unlike the first send, a failure here is reported to the caller: sending is the whole request.
        issueAndSend(user, employee.getName());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /** The caller's validation covers the rules; this catches the missing value. */
    private static void requirePassword(String temporaryPassword) {
        if (temporaryPassword == null || temporaryPassword.isBlank()) {
            throw new BadRequestException("A temporary password is required to create a login account");
        }
    }

    /** The account works at once, but its owner must replace the password before doing anything else. */
    private User saveAccount(Employee employee, String email, Role role, String temporaryPassword) {
        User user = userRepository.save(User.builder()
                .username(email)
                .email(email)
                .password(passwordEncoder.encode(temporaryPassword))
                .passwordSet(true)
                .mustChangePassword(true)
                .role(role)
                .active(true)
                .employee(employee)
                .build());
        auditService.record(AuditAction.USER_REGISTERED, "USER", String.valueOf(user.getId()),
                "user=" + user.getUsername() + " role=" + role + " employee=" + employee.getId()
                        + " temporaryPassword=true");
        return user;
    }

    private void issueAndSend(User user, String employeeName) {
        // Only the newest link works.
        tokenRepository.deleteActiveByUser(user);
        PasswordResetToken token = tokenRepository.save(PasswordResetToken.builder()
                .token(UUID.randomUUID().toString())
                .user(user)
                .expiresAt(Instant.now().plusMillis(invitationExpirationMs))
                .build());

        emailService.sendAccountInvitationEmail(user.getEmail(), employeeName, token.getToken(),
                Duration.ofMillis(invitationExpirationMs).toHours());
        auditService.record(AuditAction.INVITATION_SENT, "USER", String.valueOf(user.getId()),
                "user=" + user.getUsername());
    }

    private void assertCanCreateRole(Role role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!roleSecurityService.canCreateRole(authentication, role)) {
            throw new AccessDeniedException("Current user cannot create requested role: " + role.name());
        }
    }

    private static EmployeeDto toDto(Employee e, boolean hasAccount) {
        return EmployeeDto.builder()
                .id(e.getId())
                .name(e.getName())
                .email(e.getEmail())
                .department(e.getDepartment())
                .designation(e.getDesignation())
                .salary(e.getSalary())
                .joiningDate(e.getJoiningDate())
                .managerId(e.getManager() != null ? e.getManager().getId() : null)
                .hasAccount(hasAccount)
                .invitationPending(false)
                .build();
    }
}
