package com.paymentplatform.notification.messaging;

import com.paymentplatform.events.NotificationRequestedEvent;
import com.paymentplatform.events.Topics;
import com.paymentplatform.notification.domain.Channel;

import java.util.Arrays;
import java.util.Optional;

/**
 * Where each channel's notifications are published: the event type to use and the topic its worker reads.
 * Kept in one table, so the publisher and the topic router can never disagree.
 */
enum ChannelRoute {
    EMAIL(Channel.EMAIL, NotificationRequestedEvent.EMAIL_TYPE, Topics.NOTIFICATION_EMAIL),
    SMS(Channel.SMS, NotificationRequestedEvent.SMS_TYPE, Topics.NOTIFICATION_SMS),
    PUSH(Channel.PUSH, NotificationRequestedEvent.PUSH_TYPE, Topics.NOTIFICATION_PUSH);

    final Channel channel;
    final String eventType;
    final String topic;

    /**
     * Stores one row of the routing table.
     * Called once per constant when the enum loads.
     */
    ChannelRoute(Channel channel, String eventType, String topic) {
        this.channel = channel;
        this.eventType = eventType;
        this.topic = topic;
    }

    /**
     * Returns the route for a channel.
     * Every channel has one, so this never fails for a valid channel.
     */
    static ChannelRoute of(Channel channel) {
        return Arrays.stream(values()).filter(route -> route.channel == channel).findFirst().orElseThrow();
    }

    /**
     * Returns the route whose event type matches, if any.
     * Empty for events that are not notification requests.
     */
    static Optional<ChannelRoute> forEventType(String eventType) {
        return Arrays.stream(values()).filter(route -> route.eventType.equals(eventType)).findFirst();
    }
}
