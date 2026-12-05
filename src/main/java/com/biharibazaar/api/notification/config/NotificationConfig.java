package com.biharibazaar.api.notification.config;

import com.biharibazaar.api.notification.email.EmailSender;
import com.biharibazaar.api.notification.email.SesEmailSender;
import com.biharibazaar.api.notification.email.SmtpEmailSender;
import com.biharibazaar.api.notification.push.FcmPushSender;
import com.biharibazaar.api.notification.push.GoogleServiceAccount;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.sms.SmsSender;
import com.biharibazaar.api.notification.sms.TwilioSmsSender;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.SesV2ClientBuilder;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;

/**
 * Chooses the transports. Push and SMS stay off until their credentials are set; email uses SMTP unless
 * MAIL_PROVIDER=SES.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class NotificationConfig {

    @Bean
    public EmailSender emailSender(NotificationProperties properties, ObjectProvider<JavaMailSender> mailSender,
                                   StoreSettingsProvider storeSettings) {
        NotificationProperties.Mail mail = properties.mail();
        if (mail.provider() == NotificationProperties.Mail.Provider.SES) {
            NotificationProperties.Ses ses = mail.ses();
            if (ses.region() == null || ses.region().isBlank()) {
                throw new IllegalStateException("MAIL_PROVIDER=SES needs SES_REGION");
            }
            SesV2ClientBuilder builder = SesV2Client.builder().region(Region.of(ses.region().strip()));
            builder.credentialsProvider(ses.hasStaticCredentials()
                    ? StaticCredentialsProvider.create(AwsBasicCredentials.create(ses.accessKey(), ses.secretKey()))
                    : DefaultCredentialsProvider.builder().build());
            log.info("Email is sent through Amazon SES ({})", ses.region());
            return new SesEmailSender(builder.build(), properties, () -> storeSettings.current().supportEmail());
        }
        return new SmtpEmailSender(mailSender.getObject(), properties, () -> storeSettings.current().supportEmail());
    }

    @Bean
    public PushSender pushSender(NotificationProperties properties, ObjectMapper objectMapper, Clock clock) {
        NotificationProperties.Fcm fcm = properties.push().fcm();
        if (!fcm.isConfigured()) {
            log.info("Push notifications are off (FCM_CREDENTIALS_FILE is not set)");
            return PushSender.disabled();
        }
        GoogleServiceAccount account = GoogleServiceAccount.load(Path.of(fcm.credentialsFile().strip()), objectMapper);
        String projectId = fcm.projectId() == null || fcm.projectId().isBlank() ? account.projectId() : fcm.projectId().strip();
        if (projectId == null || projectId.isBlank()) {
            throw new IllegalStateException("Set FCM_PROJECT_ID; the service account file does not name a project");
        }
        log.info("Push notifications are sent through Firebase project {}", projectId);
        return new FcmPushSender(http(fcm.apiUrl(), fcm.connectTimeout(), fcm.readTimeout()), account, projectId,
                objectMapper, clock);
    }

    @Bean
    public SmsSender smsSender(NotificationProperties properties, ObjectMapper objectMapper) {
        NotificationProperties.Twilio twilio = properties.sms().twilio();
        if (!twilio.isConfigured()) {
            log.info("SMS is off (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_FROM are not all set)");
            return SmsSender.disabled();
        }
        log.info("SMS is sent through Twilio");
        return new TwilioSmsSender(http(twilio.apiUrl(), twilio.connectTimeout(), twilio.readTimeout()), twilio, objectMapper);
    }

    private static RestClient http(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(connectTimeout)
                        .withReadTimeout(readTimeout)))
                .build();
    }
}
