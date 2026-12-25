package com.paymentplatform.notification.api;

import com.paymentplatform.common.web.CurrentUser;
import com.paymentplatform.notification.domain.Notification;
import com.paymentplatform.notification.service.NotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** A user's notification inbox. Users may only read their own notifications. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUser currentUser;

    /**
     * Receives the notification service and the current-user helper used for ownership checks.
     * The controller only translates HTTP to service calls and back.
     */
    public NotificationController(NotificationService notificationService, CurrentUser currentUser) {
        this.notificationService = notificationService;
        this.currentUser = currentUser;
    }

    /**
     * Lists a user's most recent notifications, newest first: an inbox of what they were told.
     * Returns at most {@code limit} entries, 20 by default and 100 at most.
     */
    @GetMapping
    public List<NotificationResponse> recent(@RequestParam UUID userId,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        currentUser.requireSelf(userId);
        return notificationService.recent(userId, limit).stream().map(NotificationResponse::from).toList();
    }

    /**
     * Returns one notification, including its delivery status.
     * Returns 404 if it does not exist, and 403 if it belongs to someone else.
     */
    @GetMapping("/{id}")
    public NotificationResponse get(@PathVariable UUID id) {
        Notification notification = notificationService.get(id);
        currentUser.requireSelf(notification.getUserId());
        return NotificationResponse.from(notification);
    }
}
