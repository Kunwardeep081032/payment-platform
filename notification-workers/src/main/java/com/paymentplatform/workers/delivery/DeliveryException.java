package com.paymentplatform.workers.delivery;

/**
 * One try at delivery failed. Retryable failures, such as a timeout or a 5xx answer, may work on another try;
 * permanent ones, such as a rejected address, never will, so the retrying decorator gives up on them at once.
 */
public class DeliveryException extends RuntimeException {

    private final boolean retryable;

    /**
     * Builds the exception; prefer the {@link #retryable} and {@link #permanent} factories.
     * The message ends up in the delivery report, so it must not contain the message body.
     */
    private DeliveryException(String message, Throwable cause, boolean retryable) {
        super(message, cause);
        this.retryable = retryable;
    }

    /**
     * A failure that may go away, such as the mail server being unreachable.
     * The retrying decorator tries again after a pause.
     */
    public static DeliveryException retryable(String message, Throwable cause) {
        return new DeliveryException(message, cause, true);
    }

    /**
     * A failure that will happen every time, such as an address the provider rejects.
     * The retrying decorator gives up at once.
     */
    public static DeliveryException permanent(String message, Throwable cause) {
        return new DeliveryException(message, cause, false);
    }

    /**
     * Tells whether another try could succeed.
     * Decided by the sender, which knows its provider's errors.
     */
    public boolean isRetryable() {
        return retryable;
    }
}
