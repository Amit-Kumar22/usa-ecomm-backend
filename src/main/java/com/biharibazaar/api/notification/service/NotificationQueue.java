package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.crypto.FieldEncryptor;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.company.domain.CompanySettings;
import com.biharibazaar.api.company.repository.CompanySettingsRepository;
import com.biharibazaar.api.notification.NotificationService.Recipient;
import com.biharibazaar.api.notification.delivery.MessageContent;
import com.biharibazaar.api.notification.delivery.NotificationDispatcher;
import com.biharibazaar.api.notification.domain.InAppNotification;
import com.biharibazaar.api.notification.domain.Notification;
import com.biharibazaar.api.notification.domain.NotificationCategory;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationPreference;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.repository.InAppNotificationRepository;
import com.biharibazaar.api.notification.repository.NotificationPreferenceRepository;
import com.biharibazaar.api.notification.repository.NotificationRepository;
import com.biharibazaar.api.notification.sms.SmsSender;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Turns a {@link Message} into queued rows, one per allowed channel, plus an in-app entry. Joins the
 * caller's transaction; the rows are sent right after it commits, and by the job if that fails.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationQueue {

    private final NotificationRepository notificationRepository;
    private final InAppNotificationRepository inAppRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;
    private final CompanySettingsRepository companySettingsRepository;
    private final EmailRenderer renderer;
    private final NotificationLinks links;
    private final UnsubscribeTokens unsubscribeTokens;
    private final FieldEncryptor encryptor;
    private final ObjectMapper objectMapper;
    private final PushSender pushSender;
    private final SmsSender smsSender;
    private final NotificationDispatcher dispatcher;
    private final Clock clock;

    @Transactional
    public void enqueue(Recipient recipient, Message message) {
        User user = null;
        if (recipient.userId() != null) {
            user = userRepository.findById(recipient.userId()).orElse(null);
            if (user == null || user.getStatus() == UserStatus.DELETED) {
                log.debug("{} not queued: the account no longer exists", message.template());
                return;
            }
        }
        NotificationCategory category = message.template().getCategory();
        NotificationPreference preference = null;
        if (user != null) {
            Long userId = user.getId();
            preference = preferenceRepository.findByUserId(userId).orElseGet(() -> NotificationPreference.defaults(userId));
        }
        Instant now = clock.instant();
        List<Long> queued = new ArrayList<>();
        if (message.email() != null && recipient.email() != null) {
            email(recipient, user, message, now).ifPresent(queued::add);
        }
        if (message.push() != null && user != null && pushSender.isEnabled() && preference.allowsPush(category)) {
            Message.Push push = message.push();
            queue(user.getId(), NotificationChannel.PUSH, message, null, push.title(),
                    new MessageContent.PushContent(push.title(), push.body(), push.data()), now).ifPresent(queued::add);
        }
        if (message.sms() != null && user != null && smsSender.isEnabled() && preference.allowsSms(category)
                && user.getPhone() != null && !user.getPhone().isBlank()) {
            queue(user.getId(), NotificationChannel.SMS, message, user.getPhone(), null,
                    new MessageContent.SmsContent(message.sms().text()), now).ifPresent(queued::add);
        }
        if (message.inApp() != null && user != null) {
            inApp(user, message);
        }
        if (!queued.isEmpty()) {
            AfterCommit.run(() -> dispatcher.dispatchSoon(queued));
        }
    }

    private Optional<Long> email(Recipient recipient, User user, Message message, Instant now) {
        EmailRenderer.Footer footer = null;
        Map<String, String> headers = Map.of();
        if (message.template().getCategory() == NotificationCategory.MARKETING) {
            if (user == null || !user.isMarketingOptIn()) {
                log.debug("{} email not queued: no marketing consent", message.template());
                return Optional.empty();
            }
            Optional<CompanySettings> company = companySettingsRepository.findBySingleton(1);
            if (company.isEmpty()) {
                log.warn("{} email not sent: marketing email needs a postal address; save the company settings",
                        message.template());
                return Optional.empty();
            }
            String token = unsubscribeTokens.issue(user.getPublicId());
            footer = new EmailRenderer.Footer(links.unsubscribe(token), links.preferences(), postalAddress(company.get()));
            headers = unsubscribeHeaders(token);
        }
        String key = key(message, NotificationChannel.EMAIL);
        if (key != null && notificationRepository.existsByDedupKey(key)) {
            return Optional.empty();
        }
        String html;
        try {
            html = renderer.render(recipient, message.email(), footer);
        } catch (RuntimeException ex) {
            log.error("Email {} could not be rendered", message.email().view(), ex);
            return Optional.empty();
        }
        return save(user == null ? null : user.getId(), NotificationChannel.EMAIL, message, recipient.email(),
                message.email().subject(), new MessageContent.EmailContent(html, headers), key, now);
    }

    private Map<String, String> unsubscribeHeaders(String token) {
        Map<String, String> headers = new LinkedHashMap<>();
        String oneClick = links.oneClickUnsubscribe(token);
        if (oneClick != null) {
            headers.put("List-Unsubscribe", "<" + oneClick + ">");
            headers.put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
        } else {
            headers.put("List-Unsubscribe", "<" + links.unsubscribe(token) + ">");
        }
        return headers;
    }

    private Optional<Long> queue(Long userId, NotificationChannel channel, Message message, String recipient,
                                 String subject, Object content, Instant now) {
        String key = key(message, channel);
        if (key != null && notificationRepository.existsByDedupKey(key)) {
            return Optional.empty();
        }
        return save(userId, channel, message, recipient, subject, content, key, now);
    }

    private Optional<Long> save(Long userId, NotificationChannel channel, Message message, String recipient,
                                String subject, Object content, String key, Instant now) {
        String json;
        try {
            json = objectMapper.writeValueAsString(content);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise a " + channel + " message", ex);
        }
        Notification notification = notificationRepository.save(new Notification(userId, channel, message.template(),
                recipient, subject, encryptor.encrypt(json), key, now));
        return Optional.of(notification.getId());
    }

    private void inApp(User user, Message message) {
        String key = message.dedupKey() == null ? null : message.dedupKey() + ":IN_APP";
        if (key != null && inAppRepository.existsByDedupKey(key)) {
            return;
        }
        Message.InApp inApp = message.inApp();
        inAppRepository.save(new InAppNotification(user.getId(), message.template(), inApp.title(), inApp.body(),
                inApp.link(), inApp.referenceType(), inApp.referenceId(), key));
    }

    private static String key(Message message, NotificationChannel channel) {
        return message.dedupKey() == null ? null : message.dedupKey() + ":" + channel;
    }

    private static List<String> postalAddress(CompanySettings company) {
        return Stream.of(company.getLegalName(), company.getAddressLine1(), company.getAddressLine2(),
                        company.getCity() + ", " + company.getState() + " " + company.getPostalCode(),
                        company.getCountryCode())
                .filter(Objects::nonNull).filter(line -> !line.isBlank()).toList();
    }
}
