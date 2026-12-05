package com.biharibazaar.api.inventory.config;

import com.biharibazaar.api.common.outbox.OutboxEventType;
import com.biharibazaar.api.inventory.event.VariantRestockedEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class InventoryEventsConfig {

    @Bean
    public OutboxEventType variantRestockedEventType() {
        return new OutboxEventType("VARIANT_RESTOCKED", VariantRestockedEvent.class);
    }
}
