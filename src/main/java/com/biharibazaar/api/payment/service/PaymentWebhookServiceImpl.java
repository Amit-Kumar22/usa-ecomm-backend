package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.payment.domain.PaymentEvent;
import com.biharibazaar.api.payment.gateway.GatewayEvent;
import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.PaymentGatewayException;
import com.biharibazaar.api.payment.repository.PaymentEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentWebhookServiceImpl implements PaymentWebhookService {

    private static final Duration FIRST_RETRY_AFTER = Duration.ofMinutes(2);

    private final PaymentGateway gateway;
    private final PaymentEventRepository eventRepository;
    private final PaymentEventProcessor processor;
    private final Clock clock;

    @Override
    public void receive(Map<String, String> headers, byte[] rawBody) {
        GatewayEvent event = verify(headers, rawBody);
        if (eventRepository.existsByPaypalEventId(event.id())) {
            log.info("PayPal event {} was already received", event.id());
            return;
        }
        Instant now = Instant.now(clock);
        PaymentEvent stored;
        try {
            stored = eventRepository.saveAndFlush(new PaymentEvent(event.id(), event.providerType(), event.resourceId(),
                    new String(rawBody, StandardCharsets.UTF_8), now, now.plus(FIRST_RETRY_AFTER)));
        } catch (DataIntegrityViolationException ex) {
            if (eventRepository.existsByPaypalEventId(event.id())) {
                return;
            }
            throw ex;
        }
        log.info("PayPal event {} ({}) stored", event.id(), event.providerType());
        try {
            processor.processAsync(stored.getId());
        } catch (TaskRejectedException ex) {
            log.warn("PayPal event {} will be processed by the retry job", event.id());
        }
    }

    private GatewayEvent verify(Map<String, String> headers, byte[] rawBody) {
        try {
            return gateway.verifyAndParseWebhook(headers, rawBody);
        } catch (PaymentGatewayException ex) {
            log.warn("PayPal webhook refused: {}", ex.getMessage());
            throw switch (ex.getKind()) {
                case UNAVAILABLE -> new BusinessRuleException(ErrorCode.PAYMENT_GATEWAY_UNAVAILABLE,
                        "The webhook could not be verified right now.");
                case NOT_CONFIGURED -> new BusinessRuleException(ErrorCode.PAYMENTS_NOT_CONFIGURED,
                        "Webhooks are not configured.");
                default -> new BusinessRuleException(ErrorCode.WEBHOOK_REJECTED, "The webhook could not be verified.");
            };
        }
    }
}
