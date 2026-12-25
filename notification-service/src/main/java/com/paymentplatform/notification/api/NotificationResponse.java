package com.paymentplatform.notification.api;

import com.paymentplatform.notification.domain.Channel;
import com.paymentplatform.notification.domain.DeliveryStatus;
import com.paymentplatform.notification.domain.Notification;

import java.time.Instant;
import java.util.UUID;

/** What clients see of a notification. A separate type, so changing the entity cannot change the API by accident. */
public record NotificationResponse(
        UUID id, UUID userId, Channel channel, String recipient, String subject, String body, DeliveryStatus status,
        int attempts, Instant createdAt, Instant sentAt) {

    /**
     * Copies the fields clients may see from the entity.
     * The source event id and worker errors are internal, so they are left out.
     */
    static NotificationResponse from(Notification notification) {
        return new NotificationResponse(notification.getId(), notification.getUserId(), notification.getChannel(),
                notification.getRecipient(), notification.getSubject(), notification.getBody(),
                notification.getStatus(), notification.getAttempts(), notification.getCreatedAt(),
                notification.getSentAt());
    }
}
