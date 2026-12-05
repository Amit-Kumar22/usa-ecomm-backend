package com.biharibazaar.api.notification.controller;

import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.notification.domain.NotificationChannel;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import com.biharibazaar.api.notification.domain.NotificationTemplate;
import com.biharibazaar.api.notification.dto.AdminNotificationResponse;
import com.biharibazaar.api.notification.service.AdminNotificationService;
import com.biharibazaar.api.security.Role;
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

@Tag(name = "Admin: notifications", description = "Outgoing emails, push and SMS: what was sent, what failed, and why. "
        + "Message contents are never shown.")
@RestController
@Validated
@RequestMapping(ApiPaths.ADMIN + "/notifications")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not signed in"),
        @ApiResponse(responseCode = "403", description = "Wrong role")
})
public class AdminNotificationController {

    private final AdminNotificationService service;

    @Operation(summary = "List messages", description = "Newest first. ADMIN, SUPER_ADMIN and SUPPORT.")
    @ApiResponse(responseCode = "200", description = "A page of messages")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @GetMapping
    public PageResponse<AdminNotificationResponse> list(
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) NotificationChannel channel,
            @RequestParam(required = false) NotificationTemplate template,
            @Parameter(description = "Customer publicId") @RequestParam(required = false) String userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, channel, template, userId, page, size);
    }

    @Operation(summary = "Send a failed message again", description = "Only FAILED messages. It gets a fresh set of "
            + "attempts. ADMIN and SUPER_ADMIN.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Queued again"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "NOTIFICATION_NOT_RETRYABLE")
    })
    @PreAuthorize(Role.HAS_ADMIN)
    @PostMapping("/{notificationId}/retry")
    public AdminNotificationResponse retry(@PathVariable String notificationId) {
        return service.retry(notificationId);
    }
}
