package com.biharibazaar.api.user.service;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Who receives a customer's messages.
 */
@Component
@RequiredArgsConstructor
public class UserRecipients {

    private final UserRepository userRepository;

    /**
     * @return empty when the customer has deleted their account
     */
    @Transactional(readOnly = true)
    public Optional<NotificationService.Recipient> forUser(Long userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .map(user -> new NotificationService.Recipient(user.getEmail(), user.getFullName(), user.getId()));
    }
}
