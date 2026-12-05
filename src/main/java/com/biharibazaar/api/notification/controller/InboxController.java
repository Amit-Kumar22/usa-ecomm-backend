package com.biharibazaar.api.notification.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.dto.InAppNotificationResponse;
import com.biharibazaar.api.notification.dto.UnreadCountResponse;
import com.biharibazaar.api.notification.service.InboxService;
import com.biharibazaar.api.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Customer: notifications", description = "The bell icon. Every order, payment, delivery, refund, report, "
        + "back-in-stock and review message is also kept here, newest first, for 180 days.")
@RestController
@Validated
@RequestMapping(ApiPaths.V1 + "/me/notifications")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in")
})
public class InboxController {

    private final InboxService service;

    @Operation(summary = "List my notifications", description = "Newest first")
    @ApiResponse(responseCode = "200", description = "A page of notifications")
    @GetMapping
    public PageResponse<InAppNotificationResponse> list(
            @Parameter(description = "Only unread ones") @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(CurrentUser.publicId(), unreadOnly, page, size);
    }

    @Operation(summary = "Count unread notifications", description = "For the badge on the bell icon")
    @ApiResponse(responseCode = "200", description = "The count")
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount() {
        return service.unreadCount(CurrentUser.publicId());
    }

    @Operation(summary = "Mark one as read")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Marked; repeating it changes nothing"),
            @ApiResponse(responseCode = "404", description = "Not your notification")
    })
    @PostMapping("/{notificationId}/read")
    public InAppNotificationResponse markRead(@PathVariable String notificationId) {
        return service.markRead(CurrentUser.publicId(), notificationId);
    }

    @Operation(summary = "Mark all as read")
    @ApiResponse(responseCode = "200", description = "All read; the unread count is now 0")
    @PostMapping("/read-all")
    public UnreadCountResponse markAllRead() {
        return service.markAllRead(CurrentUser.publicId());
    }
}
