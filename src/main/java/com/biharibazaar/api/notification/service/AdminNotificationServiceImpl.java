package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.delivery.NotificationDispatcher;
import com.biharibazaar.api.notification.domain.Notification;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import com.biharibazaar.api.notification.dto.AdminNotificationResponse;
import com.biharibazaar.api.notification.repository.NotificationRepository;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminNotificationServiceImpl implements AdminNotificationService {

    private final NotificationRepository repository;
    private final UserRepository userRepository;
    private final NotificationDispatcher dispatcher;
    private final Clock clock;

    @Override
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<AdminNotificationResponse> list(NotificationStatus status, NotificationChannel channel,
                                                        NotificationTemplate template, String userId, int page, int size) {
        Specification<Notification> spec = Specification.allOf(
                equal("status", status), equal("channel", channel), equal("template", template));
        if (userId != null && !userId.isBlank()) {
            Long id = userRepository.findByPublicId(userId.strip()).map(User::getId).orElse(-1L);
            spec = spec.and(equal("userId", id));
        }
        Page<Notification> notifications = repository.findAll(spec,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        Map<Long, String> users = userRepository.findAllById(notifications.getContent().stream()
                        .map(Notification::getUserId).filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, User::getPublicId));
        return PageResponse.of(notifications, notification -> view(notification, users.get(notification.getUserId())));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public AdminNotificationResponse retry(String notificationId) {
        Notification notification = repository.findByPublicId(notificationId)
                .orElseThrow(() -> NotFoundException.of("Notification", notificationId));
        notification = repository.findByIdForUpdate(notification.getId()).orElseThrow();
        if (!notification.isRetryable()) {
            throw new ConflictException(ErrorCode.NOTIFICATION_NOT_RETRYABLE,
                    "Only FAILED messages whose content is still stored can be sent again.");
        }
        notification.retry(Instant.now(clock));
        Long id = notification.getId();
        AfterCommit.run(() -> dispatcher.dispatchSoon(List.of(id)));
        log.info("Notification {} queued again by an admin", notificationId);
        String userPublicId = notification.getUserId() == null ? null
                : userRepository.findById(notification.getUserId()).map(User::getPublicId).orElse(null);
        return view(notification, userPublicId);
    }

    private static <T> Specification<Notification> equal(String attribute, T value) {
        return value == null ? null : (root, query, cb) -> cb.equal(root.get(attribute), value);
    }

    private static AdminNotificationResponse view(Notification notification, String userPublicId) {
        return new AdminNotificationResponse(notification.getPublicId(), userPublicId, notification.getChannel(),
                notification.getTemplate(), notification.getCategory(), notification.getRecipient(), notification.getSubject(),
                notification.getStatus(), notification.getAttempts(), notification.getLastError(),
                notification.getNextAttemptAt(), notification.getSentAt(), notification.getCreatedAt(),
                notification.isRetryable());
    }
}
