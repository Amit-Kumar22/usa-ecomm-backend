package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.sms.SmsSender;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SmsChannelSender implements ChannelSender {

    private final SmsSender smsSender;
    private final ObjectMapper objectMapper;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SMS;
    }

    @Override
    public DeliveryOutcome send(OutgoingMessage message) {
        if (!smsSender.isEnabled()) {
            return DeliveryOutcome.skipped("SMS is not configured");
        }
        try {
            smsSender.send(message.recipient(), objectMapper.readValue(message.content(), MessageContent.SmsContent.class).text());
        } catch (JsonProcessingException ex) {
            throw new DeliveryException("Stored SMS content is unreadable", true, ex);
        }
        return DeliveryOutcome.delivered();
    }
}
