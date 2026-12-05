package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.email.EmailMessage;
import com.biharibazaar.api.notification.email.EmailSender;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailChannelSender implements ChannelSender {

    private final EmailSender emailSender;
    private final ObjectMapper objectMapper;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public DeliveryOutcome send(OutgoingMessage message) {
        MessageContent.EmailContent content;
        try {
            content = objectMapper.readValue(message.content(), MessageContent.EmailContent.class);
        } catch (JsonProcessingException ex) {
            throw new DeliveryException("Stored email content is unreadable", true, ex);
        }
        emailSender.send(new EmailMessage(message.recipient(), null, message.subject(), content.html(), content.headers()));
        return DeliveryOutcome.delivered();
    }
}
