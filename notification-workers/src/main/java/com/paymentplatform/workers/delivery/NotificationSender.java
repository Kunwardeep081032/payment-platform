package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;

/**
 * Delivers a notification on one channel. The real senders (email, SMS, push) and the decorators that wrap them
 * (retrying, deduplicating) all implement this, so they can be stacked in any order without the caller knowing.
 */
public interface NotificationSender {

    /**
     * Delivers the message and says what happened.
     * Throws {@link DeliveryException} when this try failed, or {@link DeliveryFailedException} when giving up.
     */
    DeliveryReceipt send(NotificationRequestedEvent request);
}
