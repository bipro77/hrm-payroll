package com.hrm.payroll.service;

import com.hrm.payroll.entity.User;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.security.DemoAccounts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Who takes part in messaging and calls, and the name shown for them. */
@Component
@RequiredArgsConstructor
public class ChatDirectory {

    private final UserRepository userRepository;
    private final DemoAccounts demoAccounts;

    public User require(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    /** Deactivated accounts and the read-only demo accounts cannot be contacted. */
    public boolean isReachable(User user) {
        return user.isActive() && !demoAccounts.isReadOnly(user.getUsername());
    }

    /** Call inside a transaction: the employee profile is loaded lazily. */
    public static String displayName(User user) {
        return user.getEmployee() != null ? user.getEmployee().getName() : user.getUsername();
    }
}
