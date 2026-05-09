package com.hrm.payroll.security;

import com.hrm.payroll.entity.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class RoleSecurityService {

    public boolean canCreateRole(Authentication authentication, Role requestedRole) {
        return currentRole(authentication)
                .map(currentRole -> currentRole.canCreate(requestedRole))
                .orElse(false);
    }

    public Optional<Role> currentRole(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(Role.AUTHORITY_PREFIX))
                .map(this::parseRole)
                .flatMap(Optional::stream)
                .findFirst();
    }

    private Optional<Role> parseRole(String authority) {
        try {
            return Optional.of(Role.fromAuthority(authority));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
