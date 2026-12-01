package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.UserAdminResponse;
import com.hrm.payroll.entity.Role;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.AuditAction;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.AuditService;
import com.hrm.payroll.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Role changes and activation for existing users.
 *
 * Rules:
 * - The caller must outrank the target user's current role.
 * - The caller can only assign a role strictly below their own.
 * - Nobody can change their own role or status.
 * - Refresh tokens are revoked on every change, so sessions must log in again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    @Transactional
    public UserAdminResponse changeRole(String actorUsername, Long targetId, Role newRole) {
        User actor = loadActor(actorUsername);
        User target = loadTarget(targetId);
        assertCanManage(actor, target);

        if (!actor.getRole().canCreate(newRole)) {
            throw new AccessDeniedException("Current user cannot assign role: " + newRole.name());
        }

        Role previous = target.getRole();
        target.setRole(newRole);
        userRepository.save(target);
        refreshTokenService.revokeAllForUser(target);
        auditService.record(AuditAction.USER_ROLE_CHANGED, "USER", String.valueOf(target.getId()),
                "user=" + target.getUsername() + " " + previous + " -> " + newRole);

        log.info("Role changed: user={} {} -> {} by {}",
                target.getUsername(), previous, newRole, actor.getUsername());
        return toResponse(target);
    }

    @Transactional
    public UserAdminResponse setActive(String actorUsername, Long targetId, boolean active) {
        User actor = loadActor(actorUsername);
        User target = loadTarget(targetId);
        assertCanManage(actor, target);

        target.setActive(active);
        userRepository.save(target);
        if (!active) {
            refreshTokenService.revokeAllForUser(target);
        }
        auditService.record(AuditAction.USER_STATUS_CHANGED, "USER", String.valueOf(target.getId()),
                "user=" + target.getUsername() + " active=" + active);

        log.info("User {} {} by {}", target.getUsername(),
                active ? "activated" : "deactivated", actor.getUsername());
        return toResponse(target);
    }

    private void assertCanManage(User actor, User target) {
        if (actor.getId().equals(target.getId())) {
            throw new AccessDeniedException("You cannot change your own role or status");
        }
        if (!actor.getRole().isHigherThan(target.getRole())) {
            throw new AccessDeniedException("You can only manage users with a lower role than your own");
        }
    }

    private User loadActor(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found"));
    }

    private User loadTarget(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
    }

    private UserAdminResponse toResponse(User user) {
        return new UserAdminResponse(
                user.getId(), user.getUsername(), user.getEmail(),
                user.getRole().name(), user.isActive());
    }
}
