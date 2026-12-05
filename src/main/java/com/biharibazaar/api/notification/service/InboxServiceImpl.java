package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.domain.InAppNotification;
import com.biharibazaar.api.notification.dto.InAppNotificationResponse;
import com.biharibazaar.api.notification.dto.UnreadCountResponse;
import com.biharibazaar.api.notification.repository.InAppNotificationRepository;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class InboxServiceImpl implements InboxService {

    private final InAppNotificationRepository repository;
    private final UserLookup userLookup;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InAppNotificationResponse> list(String userPublicId, boolean unreadOnly, int page, int size) {
        Long userId = userLookup.requireActiveCaller(userPublicId).getId();
        PageRequest pageable = PageRequest.of(page, size);
        Page<InAppNotification> notifications = unreadOnly
                ? repository.findByUserIdAndReadAtIsNullOrderByIdDesc(userId, pageable)
                : repository.findByUserIdOrderByIdDesc(userId, pageable);
        return PageResponse.of(notifications, InboxServiceImpl::view);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(String userPublicId) {
        return new UnreadCountResponse(repository.countByUserIdAndReadAtIsNull(
                userLookup.requireActiveCaller(userPublicId).getId()));
    }

    @Override
    @Transactional
    public InAppNotificationResponse markRead(String userPublicId, String notificationId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        InAppNotification notification = repository.findByPublicIdAndUserId(notificationId, user.getId())
                .orElseThrow(() -> NotFoundException.of("Notification", notificationId));
        notification.markRead(Instant.now(clock));
        return view(notification);
    }

    @Override
    @Transactional
    public UnreadCountResponse markAllRead(String userPublicId) {
        Long userId = userLookup.requireActiveCaller(userPublicId).getId();
        repository.markAllRead(userId, Instant.now(clock));
        return new UnreadCountResponse(0);
    }

    static InAppNotificationResponse view(InAppNotification notification) {
        return new InAppNotificationResponse(notification.getPublicId(), notification.getTemplate(), notification.getTitle(),
                notification.getBody(), notification.getLink(), notification.getReferenceType(), notification.getReferenceId(),
                notification.isRead(), notification.getCreatedAt());
    }
}
