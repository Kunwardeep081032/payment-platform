package com.paymentplatform.workers.delivery;

/**
 * The result of a send that did not fail: delivered now, delivered earlier, or being delivered by another worker.
 * attempts counts the tries this send needed; zero when nothing was sent this time.
 */
public record DeliveryReceipt(Outcome outcome, int attempts) {

    public enum Outcome {
        /** Delivered by this send. */
        SENT,
        /** Delivered by an earlier send; nothing was sent again. */
        ALREADY_SENT,
        /** Another worker is delivering it right now; this worker left it alone. */
        IN_PROGRESS_ELSEWHERE
    }

    /**
     * Receipt for a message a real sender delivered on its first try.
     * The retrying decorator replaces the count with the number of tries it made.
     */
    public static DeliveryReceipt sent() {
        return new DeliveryReceipt(Outcome.SENT, 1);
    }

    /**
     * Receipt for a message that was delivered before; nothing was sent this time.
     * The worker still reports it, in case the earlier report was lost.
     */
    public static DeliveryReceipt alreadySent() {
        return new DeliveryReceipt(Outcome.ALREADY_SENT, 0);
    }

    /**
     * Receipt for a message another worker is busy delivering.
     * That worker will report the result, so this one reports nothing.
     */
    public static DeliveryReceipt inProgressElsewhere() {
        return new DeliveryReceipt(Outcome.IN_PROGRESS_ELSEWHERE, 0);
    }

    /**
     * Returns a copy with the attempt count set, used by the retrying decorator.
     * Only a SENT receipt counts tries; the others sent nothing.
     */
    public DeliveryReceipt withAttempts(int attempts) {
        return outcome == Outcome.SENT ? new DeliveryReceipt(outcome, attempts) : this;
    }
}
