package com.paymentplatform.notification.domain;

/**
 * PENDING until a worker reports back; then SENT, or FAILED once the worker gives up.
 * A small state machine: the allowed moves live here, so a late or repeated report cannot corrupt the status.
 */
public enum DeliveryStatus {
    PENDING,
    SENT,
    FAILED;

    /**
     * Tells whether a notification in this status may move to {@code next}.
     * SENT is final; FAILED may still become SENT, because a retried delivery can succeed after a failure report.
     */
    public boolean canMoveTo(DeliveryStatus next) {
        return switch (this) {
            case PENDING -> next != PENDING;
            case FAILED -> next == SENT;
            case SENT -> false;
        };
    }
}
