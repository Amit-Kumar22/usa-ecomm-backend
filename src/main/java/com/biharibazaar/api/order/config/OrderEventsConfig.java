package com.biharibazaar.api.order.config;

import com.biharibazaar.api.common.outbox.OutboxEventType;
import com.biharibazaar.api.order.event.OrderPaidEvent;
import com.biharibazaar.api.order.event.OrderRefundedEvent;
import com.biharibazaar.api.order.event.OrderReviewRequiredEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OrderEventsConfig {

    @Bean
    public OutboxEventType orderPaidEventType() {
        return new OutboxEventType("ORDER_PAID", OrderPaidEvent.class);
    }

    @Bean
    public OutboxEventType orderRefundedEventType() {
        return new OutboxEventType("ORDER_REFUNDED", OrderRefundedEvent.class);
    }

    @Bean
    public OutboxEventType orderReviewRequiredEventType() {
        return new OutboxEventType("ORDER_REVIEW_REQUIRED", OrderReviewRequiredEvent.class);
    }
}
