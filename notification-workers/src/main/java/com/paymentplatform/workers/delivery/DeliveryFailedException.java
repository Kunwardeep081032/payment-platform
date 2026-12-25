package com.paymentplatform.workers.delivery;

/**
 * Delivery was given up: the failure was permanent or every allowed try failed.
 * The worker reports it, then rethrows it; the Kafka error handler moves the request to the dead-letter topic.
 */
public class DeliveryFailedException extends RuntimeException {

    private final int attempts;

    /**
     * Wraps the last failure, with the number of tries made.
     * The message says how many tries there were and why the last one failed.
     */
    public DeliveryFailedException(int attempts, DeliveryException lastFailure) {
        super("Gave up after " + attempts + (attempts == 1 ? " attempt: " : " attempts: ")
                + lastFailure.getMessage(), lastFailure);
        this.attempts = attempts;
    }

    /**
     * Returns how many tries were made before giving up.
     * Reported to notification-service, which adds it to the notification's attempt count.
     */
    public int getAttempts() {
        return attempts;
    }
}
