package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;

/**
 * Handles one type of incoming event. {@link EventDispatcher} picks the handler by event type, so an event type
 * this service does not care about, such as payment.requested, simply has no handler.
 */
interface EventHandler {

    /**
     * Returns the event type this handler accepts, such as payment.completed.
     * Two handlers may not claim the same type: the dispatcher refuses to start if they do.
     */
    String eventType();

    /**
     * Applies the event.
     * Runs in the dispatcher's transaction, after the event id was recorded as processed.
     */
    void handle(EventMessage event);
}
