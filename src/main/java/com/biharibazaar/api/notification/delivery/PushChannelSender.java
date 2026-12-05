package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.domain.DeviceToken;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.push.PushMessage;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.repository.DeviceTokenRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * Sends to every registered device of the user. Tokens that Firebase no longer knows are removed.
 */
@Slf4j
@Component
public class PushChannelSender implements ChannelSender {

    private final PushSender pushSender;
    private final DeviceTokenRepository deviceRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;

    public PushChannelSender(PushSender pushSender, DeviceTokenRepository deviceRepository, ObjectMapper objectMapper,
                             PlatformTransactionManager transactionManager) {
        this.pushSender = pushSender;
        this.deviceRepository = deviceRepository;
        this.objectMapper = objectMapper;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.PUSH;
    }

    @Override
    public DeliveryOutcome send(OutgoingMessage message) {
        if (!pushSender.isEnabled()) {
            return DeliveryOutcome.skipped("Push is not configured");
        }
        MessageContent.PushContent content;
        try {
            content = objectMapper.readValue(message.content(), MessageContent.PushContent.class);
        } catch (JsonProcessingException ex) {
            throw new DeliveryException("Stored push content is unreadable", true, ex);
        }
        List<DeviceToken> devices = transactions.execute(status ->
                deviceRepository.findByUserIdOrderByLastSeenAtDesc(message.userId()));
        if (devices == null || devices.isEmpty()) {
            return DeliveryOutcome.skipped("No registered device");
        }
        PushMessage push = new PushMessage(content.title(), content.body(), content.data());
        int delivered = 0;
        int invalid = 0;
        DeliveryException lastFailure = null;
        for (DeviceToken device : devices) {
            try {
                if (pushSender.send(device.getToken(), push) == PushSender.Result.DELIVERED) {
                    delivered++;
                } else {
                    invalid++;
                    transactions.executeWithoutResult(status -> deviceRepository.deleteByTokenHash(device.getTokenHash()));
                    log.info("Removed an expired push token of user {}", message.userId());
                }
            } catch (DeliveryException ex) {
                lastFailure = ex;
            }
        }
        if (delivered > 0) {
            return DeliveryOutcome.delivered();
        }
        if (lastFailure != null) {
            throw lastFailure;
        }
        return DeliveryOutcome.skipped(invalid + " expired device token(s) removed; no device left");
    }
}
