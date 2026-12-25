package com.paymentplatform.events;

import java.util.UUID;

/**
 * Asks a notification worker to deliver one message on one channel. Published by notification-service to the
 * channel's own topic (see {@link Topics}), so each worker only receives the messages it can deliver.
 */
public record NotificationRequestedEvent(
        UUID notificationId, UUID userId, String channel, String recipient, String subject, String body) {

    public static final String EMAIL_TYPE = "notification.email.requested";
    public static final String SMS_TYPE = "notification.sms.requested";
    public static final String PUSH_TYPE = "notification.push.requested";
}
