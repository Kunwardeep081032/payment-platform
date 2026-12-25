package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Channel;
import com.paymentplatform.notification.domain.UserContact;

import java.util.Optional;

/**
 * Knows how to address a user on one channel. NotificationService asks every channel bean, so adding a channel is
 * a new class and nothing else (strategy pattern, open/closed).
 */
public interface NotificationChannel {

    /**
     * Returns which channel this is.
     * Stored on each notification and used to pick its Kafka topic.
     */
    Channel channel();

    /**
     * Returns the user's address on this channel, or empty if the user cannot be reached on it.
     * Empty means no notification is created on this channel for this user.
     */
    Optional<String> addressOf(UserContact contact);
}
