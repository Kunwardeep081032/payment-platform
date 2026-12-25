package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Channel;
import com.paymentplatform.notification.domain.UserContact;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Email: every user has an address, because user-service requires one to register. */
@Component
class EmailChannel implements NotificationChannel {

    /**
     * Identifies this strategy as the EMAIL channel.
     * Its notifications go to the notification.email topic.
     */
    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    /**
     * Returns the user's email address.
     * Never empty, so every notified user gets an email.
     */
    @Override
    public Optional<String> addressOf(UserContact contact) {
        return Optional.of(contact.getEmail());
    }
}
