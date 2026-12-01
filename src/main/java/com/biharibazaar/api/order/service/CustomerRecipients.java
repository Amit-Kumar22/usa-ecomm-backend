package com.biharibazaar.api.order.service;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Who gets an order's emails.
 */
@Component
@RequiredArgsConstructor
public class CustomerRecipients {

    private final CustomerOrderRepository orderRepository;
    private final UserRepository userRepository;

    /**
     * @return empty when the customer has deleted their account
     */
    @Transactional(readOnly = true)
    public Optional<NotificationService.Recipient> forOrder(String orderPublicId) {
        CustomerOrder order = orderRepository.findByPublicId(orderPublicId)
                .orElseThrow(() -> new IllegalStateException("Order " + orderPublicId + " does not exist"));
        return userRepository.findById(order.getUserId())
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .map(user -> new NotificationService.Recipient(user.getEmail(), user.getFullName()));
    }
}
