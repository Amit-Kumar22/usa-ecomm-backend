package com.biharibazaar.api.order.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.issue.config.IssueProperties;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.dto.OrderDetailResponse;
import com.biharibazaar.api.order.dto.OrderSummaryResponse;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.repository.OrderStatusChangeRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class CustomerOrderServiceImpl implements CustomerOrderService {

    private final CustomerOrderRepository orderRepository;
    private final OrderStatusChangeRepository historyRepository;
    private final UserLookup userLookup;
    private final OrderShipments shipments;
    private final OrderViews views;
    private final IssueProperties issueProperties;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> list(String userPublicId, int page, int size) {
        Long userId = userLookup.requireActiveCaller(userPublicId).getId();
        return PageResponse.of(orderRepository.findByUserIdOrderByIdDesc(userId, PageRequest.of(page, size)),
                order -> new OrderSummaryResponse(order.getPublicId(), order.getOrderNumber(), order.getStatus(),
                        order.getPaymentStatus(), MoneyResponse.of(order.total()),
                        order.getItems().stream().mapToInt(OrderItem::getQuantity).sum(), order.getCreatedAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public OrderDetailResponse get(String userPublicId, String orderPublicId) {
        CustomerOrder order = own(userPublicId, orderPublicId);
        return new OrderDetailResponse(views.order(order),
                historyRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                        .map(change -> new OrderDetailResponse.TimelineEntry(change.getToStatus(), change.getOccurredAt()))
                        .toList(),
                shipments.forOrder(order.getId()).stream()
                        .filter(shipment -> shipment.status().isHandedOver()).toList(),
                OrderCancellationServiceImpl.isCancellableByCustomer(order),
                issueProperties.deadline(order).orElse(null), order.getPaidAt() != null);
    }

    @Override
    @Transactional(readOnly = true)
    public Long requireOwn(String userPublicId, String orderPublicId) {
        return own(userPublicId, orderPublicId).getId();
    }

    private CustomerOrder own(String userPublicId, String orderPublicId) {
        return orderRepository.findByPublicIdAndUserId(orderPublicId, userLookup.requireActiveCaller(userPublicId).getId())
                .orElseThrow(() -> NotFoundException.of("Order", orderPublicId));
    }
}
