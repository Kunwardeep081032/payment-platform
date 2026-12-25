package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Channel;
import com.paymentplatform.notification.domain.UserContact;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * SMS: wired in, but users have no phone number yet, so no SMS is sent.
 * When phone numbers are added to user-service and its events, return the number here; nothing else changes.
 */
@Component
class SmsChannel implements NotificationChannel {

    /**
     * Identifies this strategy as the SMS channel.
     * Its notifications go to the notification.sms topic.
     */
    @Override
    public Channel channel() {
        return Channel.SMS;
    }

    /**
     * Always empty for now: there is no phone number to send to.
     * Replace with the contact's phone number once user-service provides one.
     */
    @Override
    public Optional<String> addressOf(UserContact contact) {
        return Optional.empty();
    }
}
