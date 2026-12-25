package com.paymentplatform.events;

import java.util.UUID;

/**
 * Reported by a notification worker when it gave up delivering a message.
 * The request itself goes to the channel's dead-letter topic, where it can be inspected and replayed.
 */
public record NotificationFailedEvent(UUID notificationId, int attempts, String error) {

    public static final String TYPE = "notification.failed";
}
