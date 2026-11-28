package com.biharibazaar.api.auth.bootstrap;

import com.biharibazaar.api.auth.config.AuthProperties;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.security.password.PasswordPolicy;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Creates the first SUPER_ADMIN from {@code ADMIN_EMAIL} / {@code ADMIN_PASSWORD} on startup.
 *
 * <p>Idempotent: if a user with that email exists, it only makes sure the account holds SUPER_ADMIN and
 * never touches its password, so changing {@code ADMIN_PASSWORD} later has no effect (use password reset).
 * Startup fails if the configured password does not meet the password policy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuperAdminBootstrap implements ApplicationRunner {

    private final AuthProperties authProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AuthProperties.BootstrapAdmin admin = authProperties.bootstrapAdmin();
        if (!admin.configured()) {
            log.info("ADMIN_EMAIL not set; skipping SUPER_ADMIN bootstrap");
            return;
        }
        String email = User.normalizeEmail(admin.email());
        Optional<User> existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            User user = existing.get();
            if (!user.getRoles().contains(Role.SUPER_ADMIN)) {
                user.grantRole(Role.SUPER_ADMIN);
                log.warn("Granted SUPER_ADMIN to existing bootstrap account {}", user.getPublicId());
            }
            return;
        }
        List<String> violations = PasswordPolicy.violations(admin.password());
        if (!violations.isEmpty()) {
            throw new IllegalStateException("ADMIN_PASSWORD does not meet the password policy: " + String.join("; ", violations));
        }
        User created = userRepository.save(User.bootstrapSuperAdmin(email, admin.fullName(),
                passwordEncoder.encode(admin.password()), Instant.now(clock)));
        log.info("Created bootstrap SUPER_ADMIN {}", created.getPublicId());
    }
}
