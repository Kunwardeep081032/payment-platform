package com.paymentplatform.payment.domain;

/**
 * A status change the state machine does not allow, such as completing a payment that already failed.
 * Extends IllegalArgumentException so the shared Kafka error handler sends the event to the dead-letter
 * topic instead of retrying it forever: retrying can never make an invalid move valid.
 */
public class InvalidStatusTransitionException extends IllegalArgumentException {

    /**
     * Builds the exception with both statuses in the message.
     * The message is only logged, never shown to API clients.
     */
    public InvalidStatusTransitionException(ProcessingStatus from, ProcessingStatus to) {
        super("Cannot move from " + from + " to " + to);
    }
}
