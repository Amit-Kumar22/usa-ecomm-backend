package com.biharibazaar.api.user.service;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.repository.UserSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who receives operational alerts.
 */
@Component
@RequiredArgsConstructor
public class AdminRecipients {

    private final UserRepository userRepository;

    /**
     * @param configured email addresses from configuration; when empty, every active admin is used
     */
    @Transactional(readOnly = true)
    public List<NotificationService.Recipient> resolve(List<String> configured) {
        List<String> emails = configured.stream().filter(email -> !email.isBlank()).toList();
        if (!emails.isEmpty()) {
            return emails.stream().map(email -> new NotificationService.Recipient(email.strip(), null)).toList();
        }
        Map<String, NotificationService.Recipient> admins = new LinkedHashMap<>();
        for (Role role : List.of(Role.SUPER_ADMIN, Role.ADMIN)) {
            Specification<User> spec = Specification.allOf(UserSpecifications.hasRole(role),
                    UserSpecifications.hasStatus(UserStatus.ACTIVE));
            userRepository.findAll(spec).forEach(user ->
                    admins.putIfAbsent(user.getEmail(), new NotificationService.Recipient(user.getEmail(), user.getFullName())));
        }
        return List.copyOf(admins.values());
    }
}
