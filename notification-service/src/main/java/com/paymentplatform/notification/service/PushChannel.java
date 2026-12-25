package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Channel;
import com.paymentplatform.notification.domain.UserContact;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Push: wired in, but there are no registered devices yet, so no push is sent.
 * When devices can be registered, return the device token here; nothing else changes.
 */
@Component
class PushChannel implements NotificationChannel {

    /**
     * Identifies this strategy as the PUSH channel.
     * Its notifications go to the notification.push topic.
     */
    @Override
    public Channel channel() {
        return Channel.PUSH;
    }

    /**
     * Always empty for now: there is no device to send to.
     * Replace with the user's device token once devices can be registered.
     */
    @Override
    public Optional<String> addressOf(UserContact contact) {
        return Optional.empty();
    }
}
