package com.biharibazaar.api.order.service;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Who gets an order's messages.
 */
@Component
@RequiredArgsConstructor
public class CustomerRecipients {

    private final CustomerOrderRepository orderRepository;
    private final UserRecipients userRecipients;

    /**
     * @return empty when the customer has deleted their account
     */
    @Transactional(readOnly = true)
    public Optional<NotificationService.Recipient> forOrder(String orderPublicId) {
        CustomerOrder order = orderRepository.findByPublicId(orderPublicId)
                .orElseThrow(() -> new IllegalStateException("Order " + orderPublicId + " does not exist"));
        return userRecipients.forUser(order.getUserId());
    }
}
