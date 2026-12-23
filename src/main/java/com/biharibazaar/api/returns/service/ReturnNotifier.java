package com.biharibazaar.api.returns.service;

import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.returns.domain.RefundMethod;
import com.biharibazaar.api.returns.dto.ReturnResponse;
import com.biharibazaar.api.returns.repository.ReturnRequestRepository;
import com.biharibazaar.api.user.service.UserRecipients;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Tells the customer about each step of a return. Called after the change is saved; a failure only logs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ReturnNotifier {

    private final ReturnRequestRepository returns;
    private final UserRecipients recipients;
    private final NotificationService notifications;

    void requested(ReturnResponse r) {
        send(r, "REQUESTED", "We will check it and reply soon. Please keep the items until your return is approved.");
    }

    void decided(ReturnResponse r) {
        switch (r.status()) {
            case APPROVED -> send(r, "APPROVED", r.hasLabel() ? "Print the label and send the items back."
                    : "We will send you a return label or instructions shortly.");
            case REJECTED -> send(r, "REJECTED", "We cannot accept this return.");
            default -> {
            }
        }
    }

    void labelReady(ReturnResponse r) {
        if (r.hasLabel()) {
            send(r, "LABEL", "Download the label from your order page, stick it on the parcel and send it back.");
        }
    }

    void refunded(ReturnResponse r) {
        String to = r.refundMethod() == RefundMethod.STORE_CREDIT ? "your store credit"
                : "your PayPal account (it can take a few days to show)";
        send(r, "REFUNDED", "We refunded $" + r.refunded().amount() + " to " + to + ".");
    }

    private void send(ReturnResponse r, String step, String message) {
        try {
            returns.findByPublicId(r.returnId()).flatMap(found -> recipients.forUser(found.getUserId()))
                    .ifPresent(recipient -> notifications.sendReturnUpdate(recipient, new NotificationService.ReturnUpdate(
                            r.returnId(), r.orderId(), r.orderNumber(), step, message, r.staffNote())));
        } catch (RuntimeException ex) {
            log.warn("Could not queue the {} message for return {}: {}", step, r.returnId(), ex.getMessage());
        }
    }
}
