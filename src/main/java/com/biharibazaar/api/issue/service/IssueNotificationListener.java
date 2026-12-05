package com.biharibazaar.api.issue.service;

import com.biharibazaar.api.issue.event.IssueDecidedEvent;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.order.service.CustomerRecipients;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Tells the customer how their reported problem was decided.
 */
@Component
@RequiredArgsConstructor
public class IssueNotificationListener {

    private final CustomerRecipients customerRecipients;
    private final NotificationService notificationService;

    @EventListener
    public void onDecided(IssueDecidedEvent event) {
        customerRecipients.forOrder(event.orderId()).ifPresent(recipient -> notificationService.sendIssueUpdate(recipient,
                new NotificationService.OrderRef(event.orderId(), event.orderNumber()),
                new NotificationService.IssueUpdate(event.issueId(), event.status(), event.resolution())));
    }
}
