package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.Outbox;
import com.paymentplatform.events.NotificationRequestedEvent;
import com.paymentplatform.notification.domain.Notification;
import com.paymentplatform.notification.service.NotificationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Adapter that implements the NotificationEventPublisher port with the transactional outbox.
 * Keyed by user id, so one user's notifications on a channel are delivered in the order they were created.
 */
@Component
class OutboxNotificationPublisher implements NotificationEventPublisher {

    private final Outbox outbox;

    /**
     * Receives the shared outbox from common-lib.
     * The outbox saves events in the caller's transaction and publishes them to Kafka afterwards.
     */
    OutboxNotificationPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    /**
     * Saves the channel's request event, which ChannelTopicRouter later sends to the channel's topic.
     * The payload holds the full text, so the worker needs nothing else to deliver it.
     */
    @Override
    public void notificationRequested(Notification notification) {
        outbox.add(ChannelRoute.of(notification.getChannel()).eventType, notification.getUserId(),
                new NotificationRequestedEvent(notification.getId(), notification.getUserId(),
                        notification.getChannel().name(), notification.getRecipient(), notification.getSubject(),
                        notification.getBody()));
    }
}
