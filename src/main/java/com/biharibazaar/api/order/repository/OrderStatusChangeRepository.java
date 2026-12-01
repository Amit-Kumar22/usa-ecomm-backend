package com.biharibazaar.api.order.repository;

import com.biharibazaar.api.order.domain.OrderStatusChange;
import org.springframework.data.repository.Repository;

import java.util.List;

/**
 * Only adds and reads: history is never changed or deleted.
 */
public interface OrderStatusChangeRepository extends Repository<OrderStatusChange, Long> {

    OrderStatusChange save(OrderStatusChange change);

    List<OrderStatusChange> findByOrderIdOrderByIdAsc(Long orderId);
}
