package com.biharibazaar.api.issue.config;

import com.biharibazaar.api.common.outbox.OutboxEventType;
import com.biharibazaar.api.issue.event.IssueDecidedEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class IssueEventsConfig {

    @Bean
    public OutboxEventType issueDecidedEventType() {
        return new OutboxEventType("ISSUE_DECIDED", IssueDecidedEvent.class);
    }
}
