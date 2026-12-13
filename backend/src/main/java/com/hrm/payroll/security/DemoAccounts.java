package com.hrm.payroll.security;

import com.hrm.payroll.entity.Role;
import com.hrm.payroll.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The accounts that may look but not change anything (a public demo).
 *
 * Their passwords are meant to be shared, so they must never be able to write, and must never
 * hold an administrator role: administrators can read user accounts and the audit trail.
 * Empty by default, which switches the whole feature off.
 */
@Slf4j
@Component
public class DemoAccounts implements ApplicationRunner {

    private final Set<String> usernames;
    private final UserRepository userRepository;

    public DemoAccounts(@Value("${demo.read-only-usernames:}") String[] configured,
                        UserRepository userRepository) {
        this.usernames = Arrays.stream(configured)
                .map(DemoAccounts::normalize)
                .filter(name -> !name.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.userRepository = userRepository;
    }

    public boolean isReadOnly(String username) {
        return username != null && usernames.contains(normalize(username));
    }

    /** Refuses to start if a shared demo account was given administrator rights. */
    @Override
    public void run(ApplicationArguments args) {
        usernames.forEach(name -> userRepository.findByUsername(name).ifPresent(user -> {
            if (user.getRole() == Role.SUPER_ADMIN || user.getRole() == Role.ADMIN) {
                throw new IllegalStateException(
                        "demo.read-only-usernames must not contain an administrator account: " + name);
            }
        }));
        if (!usernames.isEmpty()) {
            log.info("Read-only demo accounts: {}", usernames);
        }
    }

    private static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
