package com.biharibazaar.api.order.service;

import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.pricing.service.CustomerOrderHistory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderHistory implements CustomerOrderHistory {

    private final CustomerOrderRepository orderRepository;

    @Override
    public boolean hasOrders(Long userId) {
        return orderRepository.existsByUserIdAndStatusNot(userId, OrderStatus.EXPIRED);
    }
}
