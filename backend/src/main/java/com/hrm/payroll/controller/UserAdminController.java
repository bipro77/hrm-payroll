package com.hrm.payroll.controller;

import com.hrm.payroll.dto.LinkEmployeeRequest;
import com.hrm.payroll.dto.UpdateUserRoleRequest;
import com.hrm.payroll.dto.UpdateUserStatusRequest;
import com.hrm.payroll.dto.UserAdminResponse;
import com.hrm.payroll.service.impl.UserAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Role and status management for existing users.
 *
 * Base path: /api/admin/users
 * Access: SUPER_ADMIN / ADMIN (URL rule for /api/admin/**), with extra
 * hierarchy checks in {@link UserAdminService}.
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class UserAdminController {

    private final UserAdminService userAdminService;

    @PatchMapping("/{id}/role")
    public ResponseEntity<UserAdminResponse> changeRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRoleRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(
                userAdminService.changeRole(authentication.getName(), id, request.getRole()));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<UserAdminResponse> setStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(
                userAdminService.setActive(authentication.getName(), id, request.getActive()));
    }

    /** Links an existing account to an existing employee record. */
    @PatchMapping("/{id}/employee")
    public ResponseEntity<UserAdminResponse> linkEmployee(
            @PathVariable Long id,
            @Valid @RequestBody LinkEmployeeRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(
                userAdminService.linkEmployee(authentication.getName(), id, request.getEmployeeId()));
    }
}
