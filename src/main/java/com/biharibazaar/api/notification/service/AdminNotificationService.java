package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import com.biharibazaar.api.notification.dto.AdminNotificationResponse;

public interface AdminNotificationService {

    /**
     * @param userId customer publicId, or null for all
     */
    PageResponse<AdminNotificationResponse> list(NotificationStatus status, NotificationChannel channel,
                                                 NotificationTemplate template, String userId, int page, int size);

    /**
     * Sends a FAILED message again with a fresh set of attempts.
     */
    AdminNotificationResponse retry(String notificationId);
}
