package com.biharibazaar.api.notification.sms;

import com.biharibazaar.api.notification.config.NotificationProperties;
import com.biharibazaar.api.notification.delivery.DeliveryException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Twilio Programmable Messaging REST API. Twilio handles STOP/START replies itself; US numbers need an
 * A2P 10DLC registration or a verified toll-free number before messages are delivered.
 */
@Slf4j
public class TwilioSmsSender implements SmsSender {

    private final RestClient http;
    private final NotificationProperties.Twilio properties;
    private final ObjectMapper objectMapper;

    public TwilioSmsSender(RestClient http, NotificationProperties.Twilio properties, ObjectMapper objectMapper) {
        this.http = http;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public void send(String phoneNumber, String text) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", phoneNumber);
        form.add(properties.from().startsWith("MG") ? "MessagingServiceSid" : "From", properties.from());
        form.add("Body", text);
        Answer answer;
        try {
            answer = http.post().uri("/2010-04-01/Accounts/{sid}/Messages.json", properties.accountSid())
                    .headers(headers -> headers.setBasicAuth(properties.accountSid(), properties.authToken(),
                            StandardCharsets.UTF_8))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                            response.getBody().readAllBytes()));
        } catch (RestClientException ex) {
            throw new DeliveryException("Twilio could not be reached: " + ex.getClass().getSimpleName(), false, ex);
        }
        if (answer.status() / 100 == 2) {
            return;
        }
        String code = code(answer.body());
        boolean temporary = answer.status() == 429 || answer.status() >= 500 || answer.status() == 401;
        log.warn("Twilio refused an SMS with HTTP {} (code {})", answer.status(), code);
        throw new DeliveryException("Twilio answered HTTP " + answer.status() + " code " + code, !temporary);
    }

    private String code(byte[] body) {
        try {
            return objectMapper.readTree(body).path("code").asText(null);
        } catch (IOException ex) {
            return null;
        }
    }

    private record Answer(int status, byte[] body) {
    }
}
