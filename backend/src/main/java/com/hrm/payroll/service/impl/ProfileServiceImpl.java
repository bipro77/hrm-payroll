package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.ContactDetails;
import com.hrm.payroll.dto.ProfileResponse;
import com.hrm.payroll.entity.Employee;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProfileServiceImpl implements ProfileService {

    private final UserRepository userRepository;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getProfile(String username) {
        return toResponse(findUser(username));
    }

    @Override
    public ProfileResponse updateContact(String username, ContactDetails contact) {
        User user = findUser(username);
        // The record comes from the signed-in account, never from the request.
        Employee employee = user.getEmployee();
        if (employee == null) {
            throw new BadRequestException("Your account is not linked to an employee profile");
        }

        ContactDetails updated = new ContactDetails(clean(contact.phone()), clean(contact.address()),
                clean(contact.emergencyContactName()), clean(contact.emergencyContactPhone()));
        if (!updated.equals(contactOf(employee))) {
            employee.setPhone(updated.phone());
            employee.setAddress(updated.address());
            employee.setEmergencyContactName(updated.emergencyContactName());
            employee.setEmergencyContactPhone(updated.emergencyContactPhone());
            // That it changed is recorded; the personal details themselves stay out of the log.
            auditService.record(AuditAction.PROFILE_CONTACT_UPDATED, "Employee",
                    String.valueOf(employee.getId()), "Updated own contact details");
        }
        return toResponse(user);
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ContactDetails contactOf(Employee employee) {
        return new ContactDetails(employee.getPhone(), employee.getAddress(),
                employee.getEmergencyContactName(), employee.getEmergencyContactPhone());
    }

    private static ProfileResponse toResponse(User user) {
        Employee e = user.getEmployee();
        ProfileResponse.Employment employment = e == null ? null : new ProfileResponse.Employment(
                e.getName(), e.getDepartment(), e.getDesignation(), e.getJoiningDate(), e.getSalary(),
                contactOf(e));
        return new ProfileResponse(user.getUsername(), user.getEmail(), user.getRole().name(), employment);
    }
}
