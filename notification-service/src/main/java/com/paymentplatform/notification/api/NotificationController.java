package com.paymentplatform.notification.api;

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

// TODO when login is added: users may only read their own notifications, and userId comes from the token
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * Receives the notification service.
     * The controller only translates HTTP to service calls and back.
     */
    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * Lists a user's most recent notifications, newest first: an inbox of what they were told.
     * Returns at most {@code limit} entries, 20 by default and 100 at most.
     */
    @GetMapping
    public List<NotificationResponse> recent(@RequestParam UUID userId,
                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return notificationService.recent(userId, limit).stream().map(NotificationResponse::from).toList();
    }

    /**
     * Returns one notification, including its delivery status.
     * Returns 404 if it does not exist.
     */
    @GetMapping("/{id}")
    public NotificationResponse get(@PathVariable UUID id) {
        return NotificationResponse.from(notificationService.get(id));
    }
}
