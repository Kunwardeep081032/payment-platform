package com.paymentplatform.payment.messaging;

/**
 * Handles one type of event from the ledger. {@link LedgerEventDispatcher} picks the handler by event type.
 * Strategy pattern, and open/closed: a new ledger event needs a new handler class, not a change to a switch.
 */
interface LedgerEventHandler {

    /**
     * Returns the event type this handler accepts, such as payment.completed.
     * Two handlers may not claim the same type: the dispatcher refuses to start if they do.
     */
    String eventType();

    /**
     * Applies an event, given as the JSON payload from Kafka.
     * Runs in the dispatcher's transaction, after the event id was recorded as processed.
     */
    void handle(String payload);
}
