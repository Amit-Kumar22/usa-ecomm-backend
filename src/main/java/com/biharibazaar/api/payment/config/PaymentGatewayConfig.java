package com.biharibazaar.api.payment.config;

import com.biharibazaar.api.payment.gateway.PaymentGateway;
import com.biharibazaar.api.payment.gateway.paypal.PayPalPaymentGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class PaymentGatewayConfig {

    @Bean
    public PaymentGateway paymentGateway(PaymentProperties properties, ObjectMapper objectMapper, Clock clock) {
        PaymentProperties.PayPal paypal = properties.paypal();
        if (paypal.hasCredentials()) {
            log.info("PayPal payments are enabled ({})", paypal.mode());
        } else {
            log.warn("PayPal credentials are not set; payment endpoints will answer 503");
        }
        RestClient http = RestClient.builder()
                .baseUrl(paypal.mode().baseUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(paypal.connectTimeout())
                        .withReadTimeout(paypal.readTimeout())))
                .build();
        return new PayPalPaymentGateway(http, paypal, objectMapper, clock);
    }
}
