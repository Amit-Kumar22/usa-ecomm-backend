package com.biharibazaar.api.order.config;

import com.biharibazaar.api.common.outbox.OutboxEventType;
import com.biharibazaar.api.order.event.OrderCancelledEvent;
import com.biharibazaar.api.order.event.OrderDeliveredEvent;
import com.biharibazaar.api.order.event.OrderOutForDeliveryEvent;
import com.biharibazaar.api.order.event.OrderPaidEvent;
import com.biharibazaar.api.order.event.OrderRefundedEvent;
import com.biharibazaar.api.order.event.OrderReviewRequiredEvent;
import com.biharibazaar.api.order.event.OrderShippedEvent;
import com.biharibazaar.api.order.event.PaymentFailedEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OrderEventsConfig {

    @Bean
    public OutboxEventType orderPaidEventType() {
        return new OutboxEventType("ORDER_PAID", OrderPaidEvent.class);
    }

    @Bean
    public OutboxEventType orderShippedEventType() {
        return new OutboxEventType("ORDER_SHIPPED", OrderShippedEvent.class);
    }

    @Bean
    public OutboxEventType orderDeliveredEventType() {
        return new OutboxEventType("ORDER_DELIVERED", OrderDeliveredEvent.class);
    }

    @Bean
    public OutboxEventType orderCancelledEventType() {
        return new OutboxEventType("ORDER_CANCELLED", OrderCancelledEvent.class);
    }

    @Bean
    public OutboxEventType orderRefundedEventType() {
        return new OutboxEventType("ORDER_REFUNDED", OrderRefundedEvent.class);
    }

    @Bean
    public OutboxEventType paymentFailedEventType() {
        return new OutboxEventType("PAYMENT_FAILED", PaymentFailedEvent.class);
    }

    @Bean
    public OutboxEventType orderOutForDeliveryEventType() {
        return new OutboxEventType("ORDER_OUT_FOR_DELIVERY", OrderOutForDeliveryEvent.class);
    }

    @Bean
    public OutboxEventType orderReviewRequiredEventType() {
        return new OutboxEventType("ORDER_REVIEW_REQUIRED", OrderReviewRequiredEvent.class);
    }
}
