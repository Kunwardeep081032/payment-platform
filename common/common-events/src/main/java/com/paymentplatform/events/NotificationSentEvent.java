package com.paymentplatform.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Reported by a notification worker when a message was delivered, or found to be delivered already.
 * attempts counts this delivery's tries; zero when the worker only confirms an earlier delivery.
 */
public record NotificationSentEvent(UUID notificationId, int attempts, Instant sentAt) {

    public static final String TYPE = "notification.sent";
}
