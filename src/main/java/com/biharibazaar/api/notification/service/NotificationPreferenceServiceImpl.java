package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.notification.domain.NotificationPreference;
import com.biharibazaar.api.notification.dto.NotificationPreferencesRequest;
import com.biharibazaar.api.notification.dto.NotificationPreferencesResponse;
import com.biharibazaar.api.notification.push.PushSender;
import com.biharibazaar.api.notification.repository.NotificationPreferenceRepository;
import com.biharibazaar.api.notification.sms.SmsSender;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationPreferenceServiceImpl implements NotificationPreferenceService {

    private final NotificationPreferenceRepository repository;
    private final UserLookup userLookup;
    private final UserRepository userRepository;
    private final UnsubscribeTokens unsubscribeTokens;
    private final PushSender pushSender;
    private final SmsSender smsSender;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public NotificationPreferencesResponse get(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return view(user, repository.findByUserId(user.getId()).orElseGet(() -> NotificationPreference.defaults(user.getId())));
    }

    @Override
    @Transactional
    public NotificationPreferencesResponse update(String userPublicId, NotificationPreferencesRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        if (request.smsOrderUpdates() && (user.getPhone() == null || user.getPhone().isBlank())) {
            throw ValidationException.ofField("smsOrderUpdates", "add a phone number to your profile first", "PhoneRequired");
        }
        Instant now = Instant.now(clock);
        if (user.isMarketingOptIn() != request.marketingEmails()) {
            user.updateMarketingConsent(request.marketingEmails(), now);
        }
        NotificationPreference preference = repository.findByUserId(user.getId())
                .orElseGet(() -> repository.save(new NotificationPreference(user.getId())));
        preference.update(request.pushOrderUpdates(), request.pushMarketing(), request.smsOrderUpdates(), now);
        return view(user, preference);
    }

    @Override
    @Transactional
    public void unsubscribe(String token) {
        String userPublicId = unsubscribeTokens.verify(token).orElseThrow(() -> new BusinessRuleException(
                ErrorCode.INVALID_UNSUBSCRIBE_TOKEN, "This unsubscribe link is not valid. Sign in to change your emails."));
        userRepository.findByPublicId(userPublicId)
                .filter(user -> user.getStatus() != UserStatus.DELETED)
                .filter(User::isMarketingOptIn)
                .ifPresent(user -> {
                    user.updateMarketingConsent(false, Instant.now(clock));
                    log.info("User {} unsubscribed from marketing email", user.getPublicId());
                });
    }

    private NotificationPreferencesResponse view(User user, NotificationPreference preference) {
        boolean hasPhone = user.getPhone() != null && !user.getPhone().isBlank();
        return new NotificationPreferencesResponse(true, user.isMarketingOptIn(), user.getMarketingConsentUpdatedAt(),
                preference.isPushOrderUpdates(), preference.isPushMarketing(), preference.isSmsOrderUpdates(),
                pushSender.isEnabled(), smsSender.isEnabled() && hasPhone);
    }
}
