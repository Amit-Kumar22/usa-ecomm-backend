package com.biharibazaar.api.notification.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.dto.InAppNotificationResponse;
import com.biharibazaar.api.notification.dto.UnreadCountResponse;

/**
 * The bell icon: in-app notifications of the signed-in customer.
 */
public interface InboxService {

    PageResponse<InAppNotificationResponse> list(String userPublicId, boolean unreadOnly, int page, int size);

    UnreadCountResponse unreadCount(String userPublicId);

    InAppNotificationResponse markRead(String userPublicId, String notificationId);

    UnreadCountResponse markAllRead(String userPublicId);
}
